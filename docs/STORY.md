# The whole story

One day, two old HP machines, one cable, and a question: *can we use these from a phone, without the laptop?* This is what happened on 24 December 2026, including the parts that did not work. It was built by one person with the machines on the desk and Claude Code on the laptop.

Real papers were scanned that morning. They are private, so they are not in this repository. Every picture here is a test page.

## Morning: just some scanning (10:44)

It began with an ordinary job: scan a few papers on an **HP DeskJet 2130**, then print them on an **HP LaserJet P1007**. Neither machine was on Wi-Fi. There was only one USB cable for both, so it kept moving from one to the other.

Even this had surprises:

- **Pages went in upside down and slightly tilted.** A script turned, straightened and cropped them ([finish_scan.py](../laptop/finish_scan.py)). Tilt comes back later in the story.
- **One page was longer than the glass.** It was scanned in two halves. A script matched small patches where the halves overlapped, then blended them so the join could not be seen. ([join_long_page.py](../laptop/join_long_page.py) is a tidied version of it.)
- **The scanner vanished for a moment** in the middle of the job, then came back. That comes back later too.

The LaserJet had not been used for a long time, so it got a test page first. It came out with curved white lines, two white spots and missing bits of letters. After a nudge, a second page was good enough. One pale band stayed.

![First test page with white curves, second one after a nudge](images/toner-before-after.jpg)

Printing on both sides had to be done by hand, because the P1007 cannot turn paper over. Print the front, put the sheet back with the printed side down and the top edge first, print the back. It worked the first time, and the app now gives the same instructions.

## 11:48: "Mission Impossible"

The rules: use these machines from the phone, using only the cables in the house.

The phone could not simply be plugged in. The printer cable's flat end does not fit a phone, and in USB one side must be the boss. A phone on a charging cable believes it is not.

### Everything we tried

| Idea | What happened |
|---|---|
| **Let a TV run the printer**, with the phone sending pages over Wi-Fi | It would need a TV that runs Android. The laptop remembered two TVs from HDMI, an old Samsung and a full HD one that turned out to be a Philips. |
| Look for a TV on the network | [find_tv.py](../laptop/find_tv.py) and [lan.py](../laptop/lan.py) called out in the ways smart TVs answer. No TV replied. |
| Laptop USB-C into the TV's USB port | Nothing. Both sides want to be the boss. |
| Ask the TV over HDMI | It showed the picture and did not answer questions. |
| Root the TVs | Dropped. With no Wi-Fi and nothing on them that could run a printer, success would have changed nothing, and a mistake could have killed a TV. |
| **The cable TV box** | Its information screen settled it: a cable tuner, a smartcard and the company's own software. Not Android. Out. |
| Phone → HDMI → TV → printer | HDMI carries pictures and sound, not print jobs. |
| Cut and join two cables | No. That can damage the phone or the printer. |
| **Phone → OTG adapter → printer cable** | The adapter tells the phone to be the boss. This was the one. |

### 12:57: the adapter

An OTG adapter turned up. Connected to the laptop as a test, it did nothing, which looked like bad news and was not: two bosses again. The real test was a **USB mouse in the phone**. It worked. Mission possible.

## 13:08: version 0.1, one button

The LaserJet P1007 is an awkward printer. It forgets its own software when switched off, and it speaks a language of HP's own. Two lucky finds in the Windows driver helped: the start-up file, and a demo page already in the printer's language.

So version 0.1 had one button: send the start-up file, then send HP's demo page. If that printed, the hardest part was proven.

The tools (Java and parts of Google's Android kit) refused to unpack at first, because the folder's path was too long for Windows. A shorter folder fixed it.

## 13:14: version 0.2, scanning too

"Buddy, for scanning too." The DeskJet turned out to be the friendly one. Over USB it talks like a small web site: ask for its abilities, post a scan job, fetch a JPEG.

The code was tested first against a **pretend scanner** that could be busy, refuse, cancel, or cut out halfway ([ScannerTest.java](../tests/java/home/cableprint/ScannerTest.java)).

Then the phone went off to meet the real machines, without the laptop.

![The page that came out of the LaserJet, scanned with the phone on the DeskJet](images/first-print.jpg)

That page was **printed by the phone, then scanned by the phone**. Five scans worked. The log also showed the cable dropping out dozens of times, because the adapter was loose.

## 14:02: "the click is a bit off"

Using it for real showed what was wrong:

- Tapping one button put a large grey box over all four, because the app greyed out every button while it worked.
- Saving gave no confirmation, so the same pages were saved several times.
- Turning only by 90 degrees was not enough. A slightly crooked page meant scanning again.
- And some wishes: a proper editor, sending pages to AI apps, a better design.

## 14:26: version 1.0

Everything on screen was redesigned with the Impeccable design guide, after looking at how photo editors and scanner apps do it. The harder half was invisible: printing *any* page, not just HP's demo.

- The page has to be squeezed with **JBIG**, a compression method for black-and-white pictures. Our output was compared with a page from HP's driver, and matched **byte for byte**. That check still runs in the tests.
- Greys have to become patterns of dots. A grey chart was "printed" to a file with HP's driver, using no paper, to see how dark each grey should be.
- Auto-straighten was tried on real scans tilted on purpose. Paper with a printed background pattern fooled it until it learned to look only at strong, dark ink.

Testing on the phone caught more:

- **Auto cropped away the margins** of a full page. It now crops only small things, such as cards.
- **Adding a PDF failed** because Java wants the start of a temporary file's name to have at least three letters, and ours had two.
- The test stopped once because the phone had gone to sleep and locked itself. It never taps anything unless this app is in front.

## Later that afternoon: version 1.1, for other phones

To share the project, HP's files had to come out of it. That meant replacing three things:

- **The start-up file.** The app now asks for it once, and checks that it is the right one.
- **The demo page.** The app draws its own test page.
- **HP's grey pattern.** The first pattern of our own matched HP's darkness but was several times blotchier, because the clusters of dots were not all the same shape. With identical clusters, the mid and dark greys became nearly as even as HP's.

![HP's grey pattern above, ours below, enlarged](images/grey-pattern.png)

This version also copes with phones that cannot run USB devices and with very large text, and it has help for phones with a hidden OTG switch.

### Virtual phones

There was only one real phone on the desk, so GitHub was asked to start five virtual ones: Android 10, 12, 14, 15 and 16, from a small screen to a tablet, with text up to nearly twice the normal size. A robot ([phone_test.py](../tests/phone_test.py)) taps through the whole app on each one.

The small Android 10 phone passed the first time. The others found things nobody had noticed:

- The box for the file name was a little too short for a finger.
- With large text, the editor's title took three lines and squeezed the page, and the main button of a panel could end up below the screen.
- On a tablet, panels stretched from one edge to the other.
- The Android 16 phone failed every step, but not because of the app. The virtual phone's own system had frozen and put a message on top. Such messages are now switched off, and freezes of our own app are counted from the phone's log instead.

One more gap turned up while reading a failure: nobody had ever tested choosing HP's start-up file with Android's own file picker, which is how everyone else will add it. The robot now does that too, with a made-up file.

After the fixes, all five passed. The same run draws the printer test page inside the app and checks its print data: every grey box must have more ink than the one before, and the frame must be complete on all four sides.

![The test page, turned back into a picture from the data that would go to the printer](images/test-page.png)

Virtual phones have no USB port, so they say nothing about cables. That still needs a real phone.


## What is left

- Print the app's own pages on real paper, one side and both sides.
- See how the automatic retry copes with a real loose cable.
- Check what each AI app does with the request text.
- Perhaps: more printers from the same family.

## What we would tell someone trying this

1. Work out who is the boss before buying cables.
2. Test the adapter with a mouse, not with a laptop.
3. Prove the hardest part first, with the smallest possible app.
4. Write a second program that reads your output back. It catches what staring at your own code does not.
5. Let someone use it for ten minutes. They will find what the tests do not.
