package app.expensetracker.ocr

import app.expensetracker.model.Category
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The slips that came from real phones: TrueMoney transfers and shop payments, Krungsri top-ups and
 * scan-to-pay. Each is rebuilt from where its text sits in the picture.
 */
class SlipFormatsTest {
    private fun l(t: String, left: Int, top: Int, right: Int, bottom: Int) = OcrLine(t, left, top, right, bottom)

    private fun scan(w: Int, h: Int, lines: List<OcrLine>): ReceiptReader.Scan {
        val ordered = lines.sortedWith(compareBy({ it.left >= w / 2 }, { it.top }))
        return ReceiptReader.Scan(ordered.joinToString("\n") { it.text }, lines, w, h)
    }

    // TrueMoney, money sent to a person with PromptPay: the amount alone at the top, no "Total" label.
    private val promptPay = scan(1080, 1658, listOf(
        l("฿ 173.00", 405, 255, 675, 315), l("ZAR NI ****", 258, 447, 490, 490),
        l("TrueMoney account ***-***-5399", 258, 520, 845, 555), l("From wallet", 258, 582, 468, 618),
        l("NARONGCHA****", 258, 738, 628, 780), l("08*-***-4191", 258, 808, 475, 848), l("PromptPay", 258, 872, 455, 910),
        l("Transaction date", 100, 1003, 402, 1043), l("11 Dec 2026 21:04:58", 595, 1003, 980, 1043),
        l("Reference number", 100, 1088, 435, 1128), l("50061517596879", 668, 1088, 980, 1128),
        l("Location", 100, 1200, 258, 1240), l("No data", 838, 1200, 980, 1240),
        l("Scan this QR code", 100, 1395, 435, 1435), l("to see the transaction details", 100, 1450, 625, 1490),
    ))

    // TrueMoney, a shop in Thai: the amount under the shop name and again on the "Total amount" row.
    private fun shop(name: String, amount: String, date: String) = scan(1080, 1830, listOf(
        l(name, 258, 245, 765, 290), l(amount, 258, 315, 452, 362),
        l("Payment method", 100, 470, 410, 510), l("Wallet", 870, 470, 980, 510),
        l("Transaction date", 100, 555, 402, 595), l(date, 580, 555, 980, 595),
        l("Order ID", 100, 640, 255, 680), l("O261211192003564UCAPQ", 488, 640, 980, 680),
        l("Transaction ID", 100, 722, 360, 762), l("261211192005703ZTOEX", 537, 722, 980, 762),
        l("ISV Transaction ID", 100, 806, 430, 846), l("APF261211192003P0UQJH3", 482, 806, 980, 846), l("4LK", 905, 862, 980, 900),
        l("Biller ID", 100, 970, 238, 1010), l("010753600031501", 636, 970, 980, 1010),
        l("Ref 1", 100, 1055, 185, 1095), l("401060509284001", 625, 1055, 980, 1095),
        l("Ref 2", 100, 1140, 190, 1180), l("EDC17969915974280599", 530, 1140, 980, 1180),
        l("Total amount", 100, 1262, 338, 1300), l(amount, 818, 1262, 980, 1300),
        l("Location", 100, 1372, 258, 1412), l("No data", 838, 1372, 980, 1412),
    ))

    // Krungsri, a mobile top-up: "Amount 50.00 THB", a fee line of 0.00 and a long mobile number.
    private val topUp = scan(945, 2000, listOf(
        l("Top Up Successful", 220, 75, 588, 120), l("11 Dec 2026 17:52:06", 220, 145, 553, 182),
        l("ZAR NI AUNG N", 590, 298, 906, 342), l("XXX-4-08743-X", 673, 368, 906, 402),
        l("AIS 1-2-Call!", 656, 530, 906, 575), l("XXX-0-05522-X", 673, 600, 906, 635),
        l("Amount", 40, 752, 157, 790), l("50.00 THB", 697, 748, 906, 792),
        l("Fee", 40, 818, 93, 852), l("0.00 THB", 770, 818, 906, 852),
        l("Mobile No.", 40, 972, 193, 1008), l("0801873409", 700, 972, 906, 1008),
        l("Ref No.", 40, 1130, 148, 1165), l("KSA00000001177516882", 40, 1185, 458, 1222),
        l("Scan For", 746, 1345, 858, 1380), l("Verification", 730, 1392, 874, 1428),
    ))

    // Krungsri, scan to pay a shop: a four-digit amount with a thousands comma, and short reference numbers.
    private val scanToPay = scan(945, 2000, listOf(
        l("Scan to Pay Successful", 220, 75, 682, 120), l("08 Dec 2026 15:52:55", 220, 145, 553, 182),
        l("ZAR NI AUNG N", 590, 298, 906, 342), l("XXX-4-08743-X", 673, 368, 906, 402),
        l("คาชิคิริ ออนเซนแอนด์สปา", 427, 530, 906, 575), l("010-555-8-XXXX172-5", 565, 600, 906, 635),
        l("Amount", 40, 752, 157, 790), l("1,600.00 THB", 636, 748, 906, 792),
        l("Fee", 40, 818, 93, 852), l("0.00 THB", 770, 818, 906, 852),
        l("Reference No. 1", 40, 972, 272, 1008), l("QRPAY", 790, 972, 906, 1008),
        l("Ref No. 3", 40, 1030, 175, 1065), l("23011587", 742, 1030, 906, 1065),
        l("Ref No.", 40, 1190, 148, 1225), l("KSA00000001168002830", 40, 1240, 458, 1278),
    ))

    @Test fun promptPayAmountAtTheTop() {
        val r = ReceiptReader.parse(promptPay)
        assertEquals(17_300L, r.amountSatang)
        assertEquals(LocalDate.of(2026, 12, 11), r.date)
        assertTrue(r.looksLikePayment)
    }

    @Test fun thaiShopTotal() {
        val r = ReceiptReader.parse(shop("สุกี้ตี๋น้อยพลัส-ปิงมาร์เช่ ปา", "฿ 607.00", "11 Dec 2026 19:20:07"))
        assertEquals(60_700L, r.amountSatang)
        assertEquals(Category.FOOD, r.category)
        assertEquals(LocalDate.of(2026, 12, 11), r.date)
    }

    @Test fun smallThaiShopTotal() {
        val r = ReceiptReader.parse(shop("ก่อการย่างหมูกระทะ", "฿ 5.00", "08 Dec 2026 19:33:49"))
        assertEquals(500L, r.amountSatang)
        assertEquals(Category.FOOD, r.category)
    }

    @Test fun topUpIsABillAndTheFeeIsNotTheAmount() {
        val r = ReceiptReader.parse(topUp)
        assertEquals(5_000L, r.amountSatang)
        assertEquals(Category.BILLS, r.category)
        assertEquals(LocalDate.of(2026, 12, 11), r.date)
    }

    @Test fun scanToPayThousandsAmount() {
        val r = ReceiptReader.parse(scanToPay)
        assertEquals(160_000L, r.amountSatang)
        assertEquals(Category.HEALTH, r.category)
        assertEquals(LocalDate.of(2026, 12, 8), r.date)
    }

    @Test fun marksPointAtTheWordsThatWereRead() {
        val r = ReceiptReader.parse(topUp)
        val amount = r.marks.first { it.kind == ReceiptReader.MarkKind.AMOUNT }
        assertEquals(748, amount.top); assertEquals(697, amount.left)
        assertEquals(530, r.marks.first { it.kind == ReceiptReader.MarkKind.CATEGORY }.top)
        assertEquals(145, r.marks.first { it.kind == ReceiptReader.MarkKind.DATE }.top)
        assertEquals(945, amount.imageW)
    }

    @Test fun marksOnTheBigAmountOfATransfer() {
        val r = ReceiptReader.parse(promptPay)
        assertNotNull(r.marks.firstOrNull { it.kind == ReceiptReader.MarkKind.AMOUNT && it.top == 255 })
        assertEquals(null, r.marks.firstOrNull { it.kind == ReceiptReader.MarkKind.CATEGORY })
    }

    @Test fun shopMarkIsTheBiggerAmountNotTheTotalRow() {
        val r = ReceiptReader.parse(shop("สุกี้ตี๋น้อยพลัส-ปิงมาร์เช่ ปา", "฿ 607.00", "11 Dec 2026 19:20:07"))
        assertTrue(r.marks.any { it.kind == ReceiptReader.MarkKind.AMOUNT })
    }

    @Test fun shopKeysUseTheAccountPaidToNotYourOwn() {
        val top = ReceiptReader.parse(topUp).shopKeys
        assertTrue(top.contains("acct:xxx005522x"))
        assertTrue(top.contains("name:ais12call"))
        assertTrue(top.none { it.contains("08743") })
        val pay = ReceiptReader.parse(promptPay).shopKeys
        assertTrue(pay.contains("acct:08****4191"))
        assertTrue(pay.contains("name:narongcha****"))
        assertTrue(pay.none { it.contains("5399") })
    }

    @Test fun shopKeysFromTheRef1ThatAShopPrintsOnEverySlip() {
        val a = ReceiptReader.parse(shop("ก่อการย่างหมูกระทะ", "฿ 5.00", "08 Dec 2026 19:33:49"))
        assertEquals(listOf("ref1:401060509284001"), a.shopKeys)
        val withRef = shop("ก่อการย่างหมูกระทะ", "฿ 5.00", "08 Dec 2026 19:33:49").let {
            ReceiptReader.shopKeys(it.lines.map { l -> if (l.text == "401060509284001") l.copy(text = "KB000002148977") else l })
        }
        assertEquals(listOf("ref1:kb000002148977"), withRef)
    }

    @Test fun aSlipWithOnlyYourOwnAccountHasNoShopKey() {
        assertTrue(ReceiptReader.shopKeys(listOf(l("Card number", 100, 665, 340, 700), l("xxxx-8166", 797, 665, 980, 700))).isEmpty())
    }

    @Test fun thaiNameIsNotAKey() {
        assertTrue(ReceiptReader.parse(scanToPay).shopKeys.none { it.startsWith("name:") })
        assertTrue(ReceiptReader.parse(scanToPay).shopKeys.contains("acct:0105558xxxx1725"))
    }

    @Test fun promptPayDetails() {
        val r = ReceiptReader.parse(promptPay)
        assertEquals("21:04", r.time)
        assertEquals("TrueMoney", r.app)
        assertEquals("NARONGCHA", r.payee)
    }

    @Test fun thaiShopDetails() {
        val r = ReceiptReader.parse(shop("สุกี้ตี๋น้อยพลัส-ปิงมาร์เช่ ปา", "฿ 607.00", "11 Dec 2026 19:20:07"))
        assertEquals("19:20", r.time)
        assertEquals(null, r.payee) // a Thai name the Latin recogniser cannot read
    }

    @Test fun topUpDetails() {
        val r = ReceiptReader.parse(topUp)
        assertEquals("17:52", r.time)
        assertEquals(null, r.app) // the bank is only a logo on this slip, so there is no text to read
        assertEquals("AIS 1-2-Call!", r.payee)
    }

    @Test fun scanToPayDetails() {
        val r = ReceiptReader.parse(scanToPay)
        assertEquals("15:52", r.time)
    }

    @Test fun appNames() {
        assertEquals("K PLUS", ReceiptReader.appOf("Transfer successful K PLUS"))
        assertEquals("KBZPay", ReceiptReader.appOf("KBZPay payment"))
        assertEquals("PromptPay", ReceiptReader.appOf("PromptPay"))
        assertEquals(null, ReceiptReader.appOf("Hello"))
    }

    @Test fun payeeFromALabelRow() {
        val lines = listOf(l("To", 40, 100, 90, 130), l("Cafe Amazon", 600, 100, 900, 130), l("Amount", 40, 200, 200, 230))
        assertEquals("Cafe Amazon", ReceiptReader.payee(lines))
    }
}
