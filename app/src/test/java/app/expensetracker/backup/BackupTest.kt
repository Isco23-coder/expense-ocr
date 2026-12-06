package app.expensetracker.backup

import app.expensetracker.data.Expense
import app.expensetracker.model.Currency
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupTest {
    private fun e(
        amount: Long = 35800, note: String = "Grab", day: Long = 20000, at: Long = 1000, wallet: String = "THB",
        image: String? = null, hash: String? = null,
    ) = Expense(id = at, amountSatang = amount, category = "TRANSPORT", epochDay = day, note = note, imagePath = image, imageHash = hash, createdAt = at, profile = wallet)

    @Test fun jsonKeepsTextExactly() {
        val tricky = "ร้าน \"ก\" \\ new\nline\ttab ကော်ဖီ 😀 \u0001"
        val back = Json.parse(Json.write(mapOf("a" to tricky, "n" to -5L, "x" to null, "l" to listOf(1L, true)))) as Map<*, *>
        assertEquals(tricky, back["a"])
        assertEquals(-5L, back["n"])
        assertNull(back["x"])
        assertEquals(listOf(1L, true), back["l"])
    }

    @Test fun jsonRejectsGarbage() {
        for (bad in listOf("", "{", "[1,", "{\"a\":}", "nul", "{} extra", "\"open")) {
            try { Json.parse(bad); fail("accepted: $bad") } catch (_: Json.ParseError) {}
        }
    }

    @Test fun backupRoundTripKeepsBothWallets() {
        val items = listOf(
            e(note = "Coffee ☕", image = "/data/user/0/app/files/receipts/abc.webp", hash = "h1"),
            e(amount = 450_000, note = "ကော်ဖီ", at = 2000, wallet = "MMK"),
        )
        val parsed = Backup.fromJson(Backup.toJson(items, Currency.MMK, "1.6.0", 5L))
        assertEquals(Currency.MMK, parsed.wallet)
        assertEquals(2, parsed.rows.size)
        val a = parsed.rows[0]
        assertEquals("receipts/abc.webp", a.image) // a name in the zip, not a phone path
        assertEquals("h1", a.expense.imageHash)
        assertEquals("Coffee ☕", a.expense.note)
        assertEquals(35800L, a.expense.amountSatang)
        assertEquals("MMK", parsed.rows[1].expense.profile)
        assertNull(parsed.rows[1].image)
        assertEquals("ကော်ဖီ", parsed.rows[1].expense.note)
    }

    @Test fun restoringTwiceAddsNothing() {
        val rows = Backup.fromJson(Backup.toJson(listOf(e(), e(at = 2000)), Currency.THB, "1.6.0", 0)).rows
        val existing = listOf(e().copy(id = 9))
        assertEquals(1, Backup.newRows(existing, rows).size)
        assertEquals(0, Backup.newRows(existing + e(at = 2000), rows).size)
    }

    @Test fun sameAmountInAnotherWalletIsNotADuplicate() {
        val rows = Backup.fromJson(Backup.toJson(listOf(e(wallet = "MMK")), Currency.THB, "1.6.0", 0)).rows
        assertEquals(1, Backup.newRows(listOf(e(wallet = "THB")), rows).size)
    }

    @Test fun twoIdenticalRowsInOneFileBothSurvive() {
        // Same minute, same amount and note, different save time: two real expenses.
        val rows = Backup.fromJson(Backup.toJson(listOf(e(at = 1), e(at = 2)), Currency.THB, "1.6.0", 0)).rows
        assertEquals(2, Backup.newRows(emptyList(), rows).size)
    }

    @Test fun notABackup() {
        for (bad in listOf("[]", "{\"app\":\"Other\"}", "{\"app\":\"SlipSnap\"}", "not json")) {
            try { Backup.fromJson(bad); fail("accepted: $bad") } catch (_: Backup.BackupException) {}
        }
    }

    @Test fun newerFormatIsRefused() {
        try { Backup.fromJson("{\"app\":\"SlipSnap\",\"format\":99,\"expenses\":[]}"); fail() } catch (x: Backup.BackupException) {
            assertTrue(x.message!!.contains("newer"))
        }
    }

    @Test fun oldWalletlessRowsAreBaht() {
        val json = "{\"app\":\"SlipSnap\",\"format\":1,\"expenses\":[{\"day\":1,\"amount\":5,\"createdAt\":1}]}"
        assertEquals("THB", Backup.fromJson(json).rows[0].expense.profile)
    }

    @Test fun pictureNamesCannotEscape() {
        assertTrue(Backup.safeName("3f2a-91.webp"))
        for (bad in listOf("", "../x.jpg", "a/b.jpg", ".hidden", "a\\b", "x".repeat(200))) assertFalse(bad, Backup.safeName(bad))
    }
}

class BackupZipTest {
    private fun tmp() = java.nio.file.Files.createTempDirectory("bk").toFile()

    private fun exp(img: File?, note: String, at: Long, wallet: String = "THB") = Expense(
        id = at, amountSatang = 10_000, category = "FOOD", epochDay = 20000, note = note,
        imagePath = img?.absolutePath, imageHash = img?.let { "hash$at" }, createdAt = at, profile = wallet,
    )

    @Test fun picturesSurviveABackupAndRestore() {
        val old = tmp()
        val pic = File(old, "r1.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val gone = File(old, "gone.webp") // never written: a picture that is missing from the phone
        val items = listOf(exp(pic, "with picture", 1), exp(gone, "lost picture", 2, "MMK"), exp(null, "no picture", 3))
        val zip = File(old, "b.zip")
        val made = Backup.write(zip, items, Currency.THB, "1.6.0")
        assertEquals(1, made.pictures)
        assertEquals(1, made.missing)

        // A fresh phone: nothing saved yet.
        val newCache = tmp()
        val newPictures = File(tmp(), "receipts")
        val r = Backup.read(newCache, newPictures, zip.inputStream(), emptyList())
        assertEquals(3, r.toAdd.size)
        assertEquals(0, r.duplicates)
        assertEquals(0, r.missingPictures) // the missing one was already written without a picture
        val withPic = r.toAdd.first { it.note == "with picture" }
        assertEquals("hash1", withPic.imageHash)
        assertTrue(File(withPic.imagePath!!).readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)))
        assertEquals(newPictures.absolutePath, File(withPic.imagePath!!).parentFile.absolutePath)
        assertNull(r.toAdd.first { it.note == "lost picture" }.imagePath)
        assertEquals("MMK", r.toAdd.first { it.note == "lost picture" }.profile)
        assertEquals(0, newCache.listFiles()!!.size) // scratch space is cleaned up

        // Restoring the same backup again changes nothing and copies no pictures.
        val again = Backup.read(newCache, newPictures, zip.inputStream(), r.toAdd)
        assertEquals(0, again.toAdd.size)
        assertEquals(3, again.duplicates)
        assertEquals(1, newPictures.listFiles()!!.size)
    }

    @Test fun zipWithOutsidePathsIsHarmless() {
        val dir = tmp()
        val victim = File(dir, "victim.txt").apply { writeText("keep") }
        val zip = File(dir, "evil.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(java.util.zip.ZipEntry("backup.json"))
            z.write(Backup.toJson(listOf(exp(File("x/evil.jpg"), "n", 1)), Currency.THB, "1", 0).replace("receipts/evil.jpg", "receipts/../victim.txt").toByteArray())
            z.closeEntry()
            z.putNextEntry(java.util.zip.ZipEntry("receipts/../victim.txt"))
            z.write("overwritten".toByteArray())
            z.closeEntry()
        }
        val pictures = File(dir, "receipts")
        val r = Backup.read(tmp(), pictures, zip.inputStream(), emptyList())
        assertEquals("keep", victim.readText())
        assertEquals(1, r.toAdd.size)
        assertNull(r.toAdd[0].imagePath)
        assertEquals(1, r.missingPictures)
    }

    @Test fun zipWithoutBackupJsonIsRefused() {
        val dir = tmp()
        val zip = File(dir, "other.zip")
        java.util.zip.ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(java.util.zip.ZipEntry("hello.txt")); z.write(1); z.closeEntry() }
        try { Backup.read(tmp(), File(dir, "r"), zip.inputStream(), emptyList()); fail() } catch (_: Backup.BackupException) {}
    }

    @Test fun notEvenAZipIsRefused() {
        try { Backup.read(tmp(), File(tmp(), "r"), "hello".byteInputStream(), emptyList()); fail() } catch (_: Backup.BackupException) {}
    }
}
