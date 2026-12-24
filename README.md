# Cable Print

Scan and print from an Android phone with old USB-only HP machines. No computer, no Wi-Fi, no cloud. Just a small OTG adapter and the cable that came with the printer.

| Editor | Save | AI edit | Print |
|---|---|---|---|
| ![Editor with a straighten dial](docs/images/editor.png) | ![Saving as PDF](docs/images/save.png) | ![Sending pages to an AI app](docs/images/ai.png) | ![Printing front and back](docs/images/print.png) |

It started as a joke called "Mission Impossible" and worked the same afternoon. **[Read the whole story](docs/STORY.md)**, including everything that failed.

## What it does

- **Scan** on an HP DeskJet 2130, in colour or grey, at 300 dpi.
- **Edit** like a phone's photo editor: a dial for any angle, crop, quarter turns, flip, clean-up filters. Auto finds the tilt by itself. The original scan is always kept.
- **Cover** ID numbers before you share a page.
- **Save or share** as one PDF or as pictures.
- **Print** scans, photos and PDFs on an HP LaserJet P1007, with copies and front and back.
- **Put 2 to 4 pages on one sheet**, such as both sides of an ID card at real size.
- **Send pages to ChatGPT, Gemini or Claude** with a ready request you can change, and bring the results back with Share.

The app has no internet permission. Pages leave the phone only when you share them.

## What you need

- A phone with **Android 10 or newer** that can run USB devices (most can)
- A **USB OTG adapter** for the phone's charging port
- The printer's normal USB cable (flat end to square end)
- An **HP DeskJet 2130** (USB 03F0:E111), an **HP LaserJet P1007** (USB 03F0:4817), or both

## Install

1. Copy `CablePrint.apk` from this repository's Releases page to the phone and open it. Android will ask you to allow installing from that app.
2. Connect phone → adapter → cable → machine, switch the machine on, and tap **OK** when the phone asks.
3. **Only for the LaserJet:** add HP's start-up file once, as explained below.

If nothing happens when you connect, look for an **OTG** switch in the phone's settings. OPPO, realme, OnePlus and vivo phones often have one, and it turns itself off.

### The LaserJet's start-up file

The P1007 forgets its own software every time it is switched off, so whatever it is connected to must send that software again. The file belongs to HP, so it is **not** in this repository or in the app.

If the printer has been used with a Windows computer, the file is already there. Search `C:\Windows\System32\DriverStore` for **P1005.IMG** (the P1005 and P1007 share it), copy it to the phone, then choose it under **⋮ → Printer start-up file**. The app keeps it, so you do this once.

## What has been tested

| Part | State |
|---|---|
| Scanning over USB | ✅ Real scans on a Moto G54 5G, Android 15, with version 0.2. The automatic retry after a cable slip, added later, has not met a real scanner yet. |
| Waking the LaserJet and printing | ✅ HP's own test page printed cleanly from the phone, with version 0.2 |
| Printing your own pages | ⚠️ The page format matches HP's driver byte for byte, but these pages have not been on paper yet |
| Front and back | ⚠️ Not on paper yet |
| Screens, editing, saving, importing | ✅ Version 1.0 by hand on the Moto. The current version by a robot on five virtual phones, Android 10 to 16 (see [the build recipe](.github/workflows/build.yml)) |
| Sending to AI apps | ⚠️ Whether the request text arrives with the pictures depends on each app, so it is also copied to the clipboard |
| Other printers and scanners | ❌ Not supported. [How it works](docs/HOW_IT_WORKS.md) shows where to start |

**AI can change words, stamps and faces.** Use the original scan for anything official.

## Build it

There is no Gradle. One script does everything, on Windows, Linux or macOS. You need a Java 17 JDK and an Android SDK with `platforms;android-35` and `build-tools`.

```powershell
./build.ps1          # makes build/CablePrint.apk
./tests/run.ps1      # checks the scanner, printer, PDF and straightening code, no phone needed
```

`tests/phone_test.py` taps through the whole app on an emulator. GitHub runs all of this when the code changes.

| Folder | What is in it |
|---|---|
| `src/` | The app, in plain Java |
| `res/` | Icons, colours, the list of USB machines |
| `tests/` | A pretend scanner, a separate reader for the printer's language, and the phone robot |
| `laptop/` | The scripts from the first half of the story, when a laptop was still involved |
| `docs/` | [The story](docs/STORY.md) and [how it works](docs/HOW_IT_WORKS.md) |

## Licence and thanks

GNU GPL, version 2 or later. See [LICENSE](LICENSE). The compression code is adapted from [JBIG-KIT](https://www.cl.cam.ac.uk/~mgk25/jbigkit/) by Markus Kuhn. The printer's language was understood thanks to [foo2zjs](https://github.com/koenkooi/foo2zjs), and the scanner's thanks to HP's open-source HPLIP.

This is a home project. It is not connected with HP, OpenAI, Google or Anthropic. HP, LaserJet and DeskJet are HP's trademarks.
