package app.expensetracker.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentParserTest {
    private fun amount(t: String) = PaymentParser.parse(t)?.amountSatang

    @Test fun kplusPayment() {
        assertEquals(12000L, amount("K PLUS\nชำระเงิน 120.00 บาท ให้กับ 7-Eleven คงเหลือ 5,430.25 บาท"))
    }

    @Test fun kplusTransferOut() {
        assertEquals(150000L, amount("โอนเงิน 1,500.00 บาท ไปยัง นาย ก. สำเร็จ"))
    }

    @Test fun trueMoneyEnglish() {
        val p = PaymentParser.parse("TrueMoney\nYou paid ฿89.50 to Grab")!!
        assertEquals(8950L, p.amountSatang)
        assertEquals("Grab", p.merchant)
    }

    @Test fun krungsriWithdraw() {
        assertEquals(50000L, amount("Krungsri: รายการถอน 500.00 บ. ยอดเงินคงเหลือ 2,000.00 บ."))
    }

    @Test fun balanceFirstIsSkipped() {
        assertEquals(4500L, amount("ยอดเงินคงเหลือ 9,999.00 บาท หลังชำระ 45.00 บาท"))
    }

    @Test fun incomingIgnored() {
        assertNull(PaymentParser.parse("เงินเข้า 2,000.00 บาท จาก นาย ข."))
        assertNull(PaymentParser.parse("รับโอนเงิน 300.00 บาท"))
        assertNull(PaymentParser.parse("You received ฿500.00"))
    }

    @Test fun otpIgnored() {
        assertNull(PaymentParser.parse("รหัส OTP สำหรับชำระ 120.00 บาท คือ 123456"))
    }

    @Test fun noAmountIgnored() {
        assertNull(PaymentParser.parse("ชำระบิลง่ายๆ ผ่าน K PLUS"))
    }

    @Test fun appMatching() {
        assertEquals("K PLUS", PaymentParser.appName("com.kasikorn.retail.mbanking.wap"))
        assertEquals("TrueMoney", PaymentParser.appName("th.co.truemoney.wallet"))
        assertEquals("Krungsri", PaymentParser.appName("com.krungsri.kma"))
        assertNull(PaymentParser.appName("com.whatsapp"))
    }
}
