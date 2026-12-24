# Laptop scripts

From the first half of [the story](../docs/STORY.md), when a Windows laptop still did the work. They are not needed for the app.

| Script | What it does |
|---|---|
| `scan.ps1 -Out page.bmp` | Scans the whole glass through Windows (WIA) at 300 dpi |
| `finish_scan.py in.bmp out 1.6 180` | Straightens, turns and crops a scan, then saves PNG, JPG and PDF |
| `join_long_page.py top.png bottom.png out.png` | Joins two overlapping scans of a page that is longer than the glass |
| `print.ps1 -File page.png [-Fit]` | Prints one picture on one A4 page at real size |
| `testpage.py out.png` | Makes the printer test page |
| `find_tv.py`, `lan.py` | Looked for a smart TV on the home network. Run them only on your own network |
| `read_page.py job.prn` | Lists the records inside a print job for the LaserJet P1007 |

The Python scripts need Pillow and numpy.
