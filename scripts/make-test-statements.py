#!/usr/bin/env python3
"""Makes the statement PDFs used by the tests: the TrueMoney layout with made-up header data.

    python3 scripts/make-test-statements.py path/to/thai-font.ttf
"""
import random, sys
from datetime import datetime, timedelta
from reportlab.pdfgen import canvas
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from pypdf import PdfWriter

OUT = "app/src/test/resources/"
pdfmetrics.registerFont(TTFont("T", sys.argv[1]))
A, B, C, D = ("im_onlinepayment_010000000000|400000001", "im_onlinepayment_010000000001|400000002",
              "im_disablesettle_01000000000029|4000003", "im_onlinepayment_010000000000|400000004")
P, M = "promptpay_bay_fundout", "prepaidcard_master"
ROWS = [("23 00:37:15", -3100, A), ("23 00:45:17", -6400, C), ("23 14:30:40", -41000, B), ("23 15:13:16", -9900, C),
 ("23 17:04:29", -15075, D), ("23 17:09:35", -18200, D), ("23 17:11:53", -39990, "im_multibill"), ("23 17:57:38", 450000, "bayiibankingdd01"),
 ("23 17:57:59", -28000, "0800000000"), ("23 18:39:08", -12000, P), ("23 18:47:48", -3500, P), ("24 10:22:59", -13300, A),
 ("24 10:58:59", -11800, D), ("24 11:04:40", -7500, B), ("24 11:05:44", -10000, B), ("24 13:56:58", -27000, B), ("24 14:01:57", -10000, B),
 ("24 14:08:31", -24000, P), None, ("24 14:19:38", -5500, B), ("24 14:55:15", -34250, B), ("24 15:41:01", -88900, B), ("24 18:13:44", -13100, P),
 ("24 18:14:43", -3500, P), ("24 18:18:44", -7200, M), ("24 19:01:07", -19800, B), ("24 19:56:00", -21600, A), ("24 22:45:32", -18800, M),
 ("24 22:46:17", -20900, A), ("24 22:46:42", 20900, A), ("24 23:33:44", -12400, M), ("25 00:29:31", -4500, P), ("25 00:55:21", -9800, A),
 ("25 00:55:26", 9800, A), ("25 00:56:28", -23400, M), ("25 01:42:40", -41000, C), ("25 03:33:04", -26500, M), ("25 03:34:14", 23400, M), None,
 ("25 10:15:43", -27140, D), ("25 19:24:47", -2600, C), ("25 22:00:42", -13700, A)]

def money(v): return f"{v/100:,.2f}"

def draw(name, rows, opening, password=None, algorithm="AES-128", newest_first=False):
    bal, full = opening, []
    for r in rows:
        if r is None: full.append(None); continue
        at, amt, det = r
        full.append((at, amt, det, bal, bal + amt)); bal += amt
    if newest_first: full.reverse()
    pages, cur = [], []
    for r in full:
        if r is None: pages.append(cur); cur = []
        else: cur.append(r)
    pages.append(cur)
    c = canvas.Canvas(OUT + name, pagesize=(595, 842), invariant=1)
    X = [15, 125, 175, 235, 295, 460, 520, 580]
    for n, page in enumerate(pages, 1):
        c.setFont("T", 7)
        c.drawString(420, 800, "ใบแสดงรายการ"); c.drawString(420, 790, "Statement of Account")
        c.drawString(60, 770, "ชื่อบัญชี (Account Name)"); c.drawString(160, 770, "คุณTEST PERSON")
        c.drawString(360, 770, "เลขที่บัญชี (Account no)"); c.drawString(463, 770, "0800000000")
        c.drawString(360, 745, "รอบรายการ (Statement date)"); c.drawString(463, 745, "01/12/2026 - 25/12/2026")
        for x, t in zip(X, ["วันที่", "ประเภท", "เงินออก/", "เงินเข้า", "รายละเอียด", "ยอดคงเหลือก่อนหน้า", "ยอดคงเหลือ"]): c.drawString(x + 3, 725, t)
        y = 708
        for at, amt, det, b, a in page:
            c.drawString(18, y, at); c.drawString(128, y, "เงินออก" if amt < 0 else "เงินเข้า")
            c.drawRightString(232 if amt < 0 else 292, y, money(amt))
            for k, part in enumerate(det.split("|")): c.drawString(298, y - 9 * k, part)
            c.drawRightString(517, y, money(b)); c.drawRightString(577, y, money(a))
            h = 27 if "|" in det else 18
            c.line(15, y - h + 10, 580, y - h + 10); y -= h
        c.drawRightString(577, 25, f"{n}/{len(pages)}"); c.showPage()
    c.save()
    if password:
        w = PdfWriter(clone_from=OUT + name); w.encrypt(password, algorithm=algorithm); w.write(OUT + name)
    return pages

real = [r and (r[0][:2] + "/12/2026 " + r[0][3:], r[1], r[2]) for r in ROWS]
draw("stm-real.pdf", real, 212305)
draw("stm-aes128.pdf", real, 212305, "01011990", "AES-128")
draw("stm-aes256.pdf", real, 212305, "01011990", "AES-256")
draw("stm-rc4.pdf", real, 212305, "01011990", "RC4-128")
draw("stm-newest-first.pdf", real, 212305, newest_first=True)

random.seed(7)
t, bal, rows, truth = datetime(2026, 12, 1, 0, 5), 900000, [], []
for i in range(330):
    if i and i % 22 == 0: rows.append(None)
    t += timedelta(seconds=random.randint(20, 13000))
    amt = random.choice([2000, 4000, 10000, random.randint(100, 150000)])
    amt = 500000 + random.randint(0, 999999) if bal - amt < 0 else -amt
    bal += amt
    at = t.strftime("%d/%m/%Y %H:%M:%S")
    rows.append((at, amt, random.choice([A, B, C, D, P, M, "im_multibill"]))); truth.append(f"{at}|{amt}|{bal}")
draw("stm-month.pdf", rows, 900000, "01011990")
open(OUT + "stm-month.txt", "w").write("\n".join(truth))
