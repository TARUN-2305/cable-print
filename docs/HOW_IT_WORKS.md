# How it works

Notes for anyone who wants to fix, extend or borrow this.

## USB on a phone

With an OTG adapter the phone is the USB host. Android gives apps raw access through `UsbManager`, so no driver is needed, only permission. `PlugActivity` exists because being opened by Android for a plugged-in device grants that permission, and because a loose cable would otherwise reopen the main screen over and over.

## The LaserJet P1007 (USB 03F0:4817)

A USB printer-class interface. See `Printer.java`, `Startup.java`, `Xqx.java`, `Jbig.java` and `Tone.java`.

**Waking it up.** Read the IEEE 1284 device ID. If it does not contain `FWVER`, the printer has no software yet. Send HP's file once:

```
ESC%-12345X@PJL ENTER LANGUAGE=ACL\r\n
00 AC C0 DE  <file size minus 8, big-endian>  <P1005.IMG>
ESC%-12345X
```

The app then waits up to 45 seconds for an ID that contains `FWVER`. The printer may drop off USB for a moment while it starts.

**One A4 page.** 600 dpi, two bits per dot, 4736 × 6824 printable dots starting 94 dots in from the left and top of the sheet. A PJL header is followed by `,XQX` and a list of big-endian records:

| Record | Meaning |
|---|---|
| 1 | Start of document |
| 3 | Start of page: paper size 9 (A4), resolution, width and height |
| 5, 7, 6 | Start of a data part, up to 65536 bytes of data, end of part. The first part also carries the 20-byte JBIG header |
| 4, 2 | End of page, end of document |

The picture is JBIG1: one layer, 128-line stripes, two-line template, typical prediction. The two bits of each dot are sent side by side, so the coder sees a picture 9472 dots wide.

**Grey.** Each dot has four sizes, 0 to 3. `Tone.java` builds a 48 × 48 tile of 96 identical clusters and works out, for every dot and size, the grey below which it switches on. Mid greys use less ink than a straight line would suggest, because toner spreads: grey 128 covers about a quarter of the paper.

**Front and back.** Print the odd pages. The stack goes back in with the printed side down and the top edge first. Then print the even pages in reverse order, with a blank side if the count is odd.

**Never repeat a print by itself.** A failed USB block may have partly arrived, so the app stops and says so.

## The DeskJet 2130 (USB 03F0:E111)

HP calls this LEDM. It is HTTP/1.1 over a pair of USB bulk endpoints on the vendor interface `ff/cc/00` (`ff/04/01` as a second choice). See `UsbPipe.java`, `Http.java` and `Ledm.java`.

1. `GET /Scan/ScanCaps` for the size of the glass, in 1/300 inch
2. `GET /Scan/Status` until it says `Idle`
3. `POST /Scan/Jobs` with the settings. The reply's `Location` is the job
4. `GET` the job until the page says `ReadyToUpload`, which gives `BinaryURL` and the real height
5. `GET` that address for a JPEG. Its height field can be 0, so `Jpeg.repair` fills it in

Scanning is safe to repeat, so the app starts again by itself if the cable slips.

## Editing

`Edit.java` holds only numbers: quarter turns, angle, flip, crop, look and covers. The scan itself never changes. When you tap Done, the numbers are applied to the full-size scan and the result is kept beside it. Covers are painted into that result, so what is under them is gone from anything you save, share or print. The original scan stays on the phone until you delete the page.

`Auto.java` finds tilt by turning a cloud of edge points through many angles and keeping the angle where they pile up into the sharpest lines.

## Adding another machine

- **A close relative of the P1007:** change `Printer.PRODUCT`, `res/xml/printers.xml` and the model name checked in `Startup.ready`, and use that model's own start-up file. foo2zjs lists the family.
- **Another HP scanner from that era:** try its product number in `UsbPipe.PRODUCT` and `res/xml/printers.xml`. If `/Scan/ScanCaps` answers, much of the work is done.

## Testing without the machines

`tests/run.ps1` checks our page against `tests/data/hp_driver_a4.prn`, which is HP's Windows driver printing a plain test picture to a file. `PageReader.java` turns print data back into dots. It was written separately from the writer, so the two can catch each other's mistakes.

`./build.ps1 -PhoneTest` also builds `PhoneTest.apk`. It has no screen. `tests/phone_test.py` runs it inside Cable Print on a virtual phone to draw the printer test page, make its print data and check it.
