# Crystal listing app spec

Dec 20, 2026

> Source: [Crystal listing app spec](https://claude.ai/code/artifact/f54d204d-17df-40a9-ae8a-091b7608a03b) (Claude Doc, exported 2026-12-20). Mockups: [`docs/mockups/`](mockups/README.md).

## Overview

A small Android app that organizes crystal photos by listing: start a listing, shoot and crop inside the app, then send the whole listing to the home Samba share and clear it off the phone.

Today the flow is shoot in the stock camera, edit in Google’s editor, post, then copy photos to the share by hand. Photos pile up on the phone, and finding an old listing to repost means scrolling the camera roll.

**Goals**

- Every photo belongs to a named listing with a description and date
- Basic editing (crop, rotate) without leaving the app
- She decides when a listing goes to the share; nothing moves on its own
- Phone storage stays clear once a listing is safely on the share
- Any past listing can be found by name or date and reposted in seconds

**Non-goals for v1:** posting directly to Facebook Marketplace or Depop, background removal, iPhone support.

## User flow

1. Open the app to the Listings screen and tap **New listing**.
2. Type a title (“Quartz necklace”) and an optional description and price, and pick the bulk purchases it is made from.
3. Tap **Take photos**. The in-app camera saves each photo or video straight into that listing, with a Photo / Video toggle.
4. After each shot, the photo opens in the editor for crop and rotate, or she taps **Keep** to skip editing.
5. Back on the listing, she reorders photos, deletes bad ones, or adds more.
6. She taps **Copy images to gallery**, which puts the photos in a gallery folder named after the listing (`2026-12-27 Clear quartz from Arkansas`), and picks them from there in Depop or Marketplace. The copy icons next to the title, description and price copy each one to paste in. Afterwards she taps **Remove images from gallery**.
7. When she’s ready, she taps **Send to share**. The listing uploads to the Samba share as one folder.
8. Once every file is verified on the share, the listing is marked “On share”. She chooses when the phone copy goes: right after the upload (the Remove from phone after upload setting), or later by tapping Remove from phone on the listing, for example once it has been posted. Thumbnails stay either way, and any copies in the gallery go with the phone copy.
9. To repost later, she searches “quartz”, opens the listing, and Copy images to gallery pulls the photos back down first.

## Screens

Six screens. Mock-ups of each are in the companion design.

| Screen | What it does | Key controls |
| --- | --- | --- |
| Listings | All listings, newest first, with cover thumbnail, title, date, photo count, status (On phone / Uploading / On share) and a lettered circle for each platform it is posted on (F, D, M) | Search bar, status filter, New listing button |
| New / edit listing | Title, description, price; Made from, with each bulk purchase used, its piece cost and quantity, the other cost and the total cost; photo and video grid, where tapping a photo opens the editor and tapping a video plays it full screen (tags left off for now); once saved, Posted on, with the platforms it is up for sale on | From bulk purchase dropdown, quantity − and +, remove a purchase, Take photos, reorder, delete photo, copy icons (title, description, price), Copy images to gallery / Remove images from gallery, Send to share, Remove from phone, Posted on buttons (Facebook, Depop, Mercari) |
| Camera | Full-screen CameraX preview; every shot saves into the current listing | Shutter, flash, flip, Photo / Video toggle, thumbnail of last shot (tap to play a video), Done |
| Editor | One photo at a time | Crop handles, pinch or double-tap to zoom in (the view only, not the crop), rotate 90°, aspect presets (free, 1:1, 4:5, 3:4), Reset, Save |
| Settings | Samba connection, storage rules, gallery folder and sales tax rate | Server, share, folder, username, password, Test connection, Remove from phone after upload toggle, Upload only on home Wi-Fi toggle, Gallery folder (opens Android’s folder picker), Use Pictures, Sales tax rate |
| Money | Profit year to date, sales by platform, bulk purchases, year-end report | Add purchase, year picker, Year-end report |

## Data and storage model

Each listing is a folder; the folder is the source of truth, and a local Room database is only an index for fast search.

**Folder layout on the share**

```
/Crystals/
  2026/
    2026-12-20_quartz-necklace_a1b2/
      listing.json
      01.jpg
      02.jpg
      03.jpg
```

Folder name = date, slugged title, and a short id so two listings with the same title never collide.

**listing.json**

| Field | Type | Notes |
| --- | --- | --- |
| id | string | Short unique id |
| title | string | Required |
| description | string | Text she pastes into the sale site |
| price | number | Optional |
| tags | string[] | e.g. quartz, necklace |
| createdAt | ISO date | Set on creation |
| photos | string[] | File names in display order |
| status | enum | draft, uploaded |
| uploadedAt | ISO date | Set after verified upload |
| purchases | object[] | Each bulk purchase used: `id`, `quantity` (pieces) and `pieceCost` (null if not known). Left out when there are none |
| otherCost | number | Optional; what she typed it cost beyond the purchases |
| cost | number | The total: quantity × piece cost of each purchase, plus the other cost. Left out when there is no cost or not all of it is known |
| sale | object | Set once sold (see Recording a sale) |
| postedOn | string[] | The platforms it is posted on: `facebook`, `depop`, `mercari`, in that order. Left out when there are none |

Listings saved before 2026-12-27 have `purchase` (one id, one piece at `cost`) or only `cost` (now the other cost). They still read correctly, and are written in the new form when next saved.

Because the JSON travels with the photos, the share is readable from a laptop too, and the app can rebuild its index from the share if the phone is replaced.

**Posted on.** She says where a listing is up for sale: Facebook Marketplace, Depop, Mercari, any of them or none. The app neither posts nor checks. Each tap on a saved listing’s screen saves at once, without Save, and changes nothing else, so a listing on the share stays On share. If it can’t be saved, the button goes back and a message says so. On Listings, a circle for each platform follows the date and photo count, always in the order F, D, M; a screen reader hears “Posted on Depop and Mercari”. The circles stay when the listing sells, until she turns them off. Like a sale, a change is saved on the phone only: the share gets it the next time the listing is sent.

**On the phone:** drafts live in app-private storage (not the camera roll), so photos never clutter Google Photos. After upload, only small thumbnails stay cached. Copy images to gallery puts a copy of each file, unchanged, in a folder of the listing’s own inside the gallery folder, where other apps’ photo pickers look. The gallery folder is `Pictures/` until she picks another in Settings with Android’s folder picker; on Android 10 only, which takes no videos in `Pictures/`, videos go to `Movies/`. It can be any folder in the phone’s own storage that galleries show: SD cards, cloud folders, and folders hidden by a dot or a `.nomedia` file are refused. If a picked folder is gone or can’t be written to, nothing is copied and she is told to pick another. Copies already made stay where they are when the folder changes, `DCIM/` ones from version 0.2.0 and earlier included, and can still be removed. The copies are a snapshot: later edits don’t change them. They stay until she taps Remove images from gallery, removes the listing from the phone or deletes it. Which folder is whose, where it is, and the folder she picked are kept on the phone only, never in `listing.json` or on the share. Android 8 and 9 ask for storage access on the first copy to `Pictures/`; later versions, and a picked folder, need no permission.

## Samba upload

Upload runs only when she taps Send to share, and the phone copy is deleted only after every file is verified on the share.

1. Check the phone is on the home network; if the server is unreachable, queue the listing as “Waiting for home Wi-Fi”. With Upload only on home Wi-Fi turned on, it also waits until the phone is on Wi-Fi, never mobile data.
2. Create the listing folder on the share.
3. Upload each photo to a `.part` file, then rename it to its final name.
4. Compare the remote file size with the local one for every photo.
5. Write `listing.json` last, so a folder without it is known to be incomplete.
6. Mark the listing uploaded in the local index. If Remove from phone after upload is on, delete the full-size local files and any copies in the gallery now; otherwise they stay until she taps Remove from phone on the listing.

The upload runs as a WorkManager job with a network constraint, so it survives the app closing and retries on failure. Credentials are stored with EncryptedSharedPreferences. Library: jcifs-ng (SMB2/3). SMB encryption is not required.

## Video

The in-app camera records video into the same listing, at the highest quality the phone supports, and the app never re-compresses it.

A third-party camera app’s videos were rejected by a sale platform as not high enough quality. The likely causes are a low recording resolution, a low bitrate, or the app compressing the file. This app avoids all three:

- **Resolution:** CameraX VideoCapture with a QualitySelector ordered UHD (4K) → FHD (1080p) → HD, falling back only if the phone can’t do the higher one. Default 1080p; 4K as a setting.
- **Frame rate:** 30 fps.
- **Format:** MP4 with H.264 video, the most widely accepted, and no audio track. The app never asks for the microphone. (Videos recorded before 2026-12-27 may have sound, and keep it.)
- **Bitrate:** the camera’s default for that quality, with no in-app re-encoding.
- **Upload:** the original file goes to the share and to the phone’s gallery unchanged.

The camera screen shows the active quality (e.g. “1080p · 30”) so she can see it before recording. A listing’s grid shows videos with a play badge and duration; videos are kept as recorded, with no editing (trim was dropped from the roadmap on 2026-12-20).

**Playing.** Tapping a video in the grid, or the camera’s last-shot thumbnail when it is a video, plays it full screen inside the app (Media3 ExoPlayer): whole and the right way up, with play/pause, a seek bar, and elapsed and total time. It starts right away and stops on the last frame. Leaving the app pauses it; turning the phone doesn’t. Playing never changes the file. Once a listing is removed from the phone, its videos are thumbnails with nothing to play.

**No location.** Photos and videos taken in the app never hold where they were taken: no GPS tags in a photo’s EXIF, no location in a video. The app has no location permission.

The rejected videos were recorded in Fossify Camera and uploaded to Depop. Fossify has its own video quality setting, which may have been set low. Depop doesn’t publish an exact minimum, so in milestone 1 record a 1080p clip in this app and upload it to Depop before building further. As a quick check today, recording in the phone’s stock camera app at 1080p and uploading that to Depop shows whether resolution was the cause.

## Costs, sales and profit

The app records what each bulk purchase cost and what each listing sold for, so it can show profit per item, per month and per year, and produce a year-end report for taxes. It ships as milestone 5, after repost.

**Bulk purchases (lots).** She logs each purchase once: date, supplier (Alibaba, eBay or other), item cost, shipping, import duties or customs fees, sales tax, how many pieces (lots run anywhere from about 5 to 30), notes, and a screenshot or photo of the order receipt. The purchase total is the sum of those costs. The app splits the total evenly into a cost per piece, which she can override for pieces worth more or less. A button by Sales tax fills it in from her sales tax rate: item cost × rate, rounded to the cent, with shipping and duties not taxed. She sets the rate once, from the form or in Settings; it stays on the phone. The tax changes only when she taps the button or types, and the purchase keeps the amount, not the rate.

**Linking a listing to its cost.** The listing screen’s “Made from” section lists the bulk purchases the listing uses, any number of them, with how many pieces of each: a pendant, a chain and a piece of bubble wrap, say. Its “From bulk purchase” dropdown adds one, listing her purchases newest first, each with supplier, date and pieces left; used-up ones and ones already added aren’t offered. “New bulk purchase” logs one without leaving the listing. Each row shows its piece cost, a quantity (from 1 up to the pieces available) and what those pieces cost, and can be removed. “Other cost” is what she types for anything else, such as a one-off buy. The total cost shows under them as she types. She can change any of this at any time, including after the listing sold. Supplies are ordinary purchases whose pieces are how many packages she expects from them: a $20.00 roll of bubble wrap for 100 packages is $0.20 each. The link works both ways: each purchase on the Money screen lists the listings made from it (“Beaded bracelet ×6” for six pieces), and its pieces-left count drops by the pieces they use. Editing a purchase so its piece cost changes updates the cost of every listing using it, sold ones too.

**Recording a sale.** Mark as sold asks for: date sold, platform, sale price, shipping charged to the buyer, platform fees, and shipping she paid. The platforms are Depop, Facebook Marketplace, eBay, Etsy, Mercari and Other. The form starts on the platform the listing is posted on when there is exactly one, otherwise on Depop; Edit sale starts on the one recorded. The app computes net payout and profit.

| Figure | How it’s computed |
| --- | --- |
| Piece cost | Purchase total ÷ pieces (or her override) |
| Listing cost | Sum of quantity × piece cost over the purchases it uses, plus its other cost; unknown while any piece cost is |
| Net payout | Sale price + shipping charged − platform fees − shipping paid |
| Profit | Net payout − listing cost |
| Unsold inventory value | Sum of listing costs for items not yet sold |

**Profit screen.** Totals for the year to date: gross sales, fees, cost of items sold, profit, plus a breakdown by platform and by month, and the value of unsold stock.

**Year-end report.** One tap exports, for a chosen year, a CSV of every sale and every purchase plus a PDF summary with totals by platform and receipt photos attached. Both are also saved to the share under `/Crystals/Reports/<year>/`. Gross sales are shown per platform because a platform’s Form 1099-K reports gross payments, before fees, shipping or refunds ([IRS Taxpayer Advocate](https://www.taxpayeradvocate.irs.gov/?p=35309)).

**Storage.** Each purchase is a folder under `/Crystals/Purchases/` holding `purchase.json` and the receipt photo. A sale is stored in that listing’s `listing.json` (`sale` object), so every record travels with its photos.

Note: this is record keeping, not tax advice. How the sales are reported is a question for a tax preparer; the report is meant to hand them clean numbers.

## Tech stack and architecture

Native Android in Kotlin, single activity, Jetpack Compose UI, MVVM with a repository layer.

| Concern | Choice |
| --- | --- |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Camera | CameraX (Preview + ImageCapture + VideoCapture) |
| Crop / rotate | Android-Image-Cropper (CanHub) or a small Compose cropper |
| Local index | Room, with full-text search on title, description, tags |
| Images | Coil for thumbnails |
| Video playback | Media3 ExoPlayer |
| Samba | jcifs-ng |
| Background work | WorkManager |
| Secrets | EncryptedSharedPreferences |
| DI | Hilt (optional for v1) |
| Min SDK | 26 (Android 8) |

**Modules (packages):** `ui` (one package per screen), `listing` (repository, Room DAO, folder writer), `sync` (SMB client, upload worker), `camera`, `editor`, `settings`.

## Scope and milestones

v1 is roughly two weekends of work.

| Milestone | Includes |
| --- | --- |
| 1. Listings + camera | Listings screen, new listing form, CameraX saving into listing folders, Room index |
| 2. Editor | Crop, rotate, aspect presets, save over original |
| 3. Send to share | Settings screen, jcifs-ng upload worker, verify, Remove from phone (automatic or manual), home Wi-Fi option |
| 4. Repost | Search, pull photos back from the share, Copy images to gallery, copy icons |
| 5. Money | Bulk purchases, linking listings to purchases, Mark as sold, Money screen totals, year-end report |

**Later ideas:** brightness and white-balance sliders, background removal, an “Archive” state for sold items, a sold price field.

## Open questions

- [ ] Edits: confirmed, crop and rotate are enough for v1
- [ ] Removing from the phone: decided, she chooses (automatically after upload, or later from the listing)
- [ ] Which sale fields does she want: price, size, crystal type, sold/unsold?
- [ ] SMB encryption: decided, not needed. Share path still to confirm
