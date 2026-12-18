# Tag Tracker — Legal, Disclaimer & Privacy

> **Not affiliated with Google.** Tag Tracker is an independent, open-source project. It is **not**
> created, endorsed, sponsored, or supported by Google LLC. "Google", "Find Hub", "Find My Device",
> and "Android" are trademarks of Google LLC, used here only to describe compatibility, nominatively.

## What this app is
Tag Tracker records and shows the **location history** of Bluetooth trackers that report to Google's
Find network — history that the official Find Hub app does not keep. It is intended for **personal use
by the owner of the tracker**, to keep track of **their own property**.

## Disclaimer (please read)
- Tag Tracker uses an **unofficial method** to read the Find network (the open-source
  [GoogleFindMyTools](https://github.com/leonboe1/GoogleFindMyTools)). Google provides no public API,
  and **Google may change or block this at any time**, which could stop the app working.
- Using an unofficial client **may violate Google's Terms of Service.** You use this app **at your own
  risk**, including any risk to your Google account. If you are not comfortable with that, do not use it.
- The software is provided **"AS IS", without warranty of any kind.** The authors are not liable for any
  damages, data loss, account issues, or missed/incorrect locations.

## Acceptable use — you agree that you will
- Only track trackers **you own** or are **authorised by the owner** to track.
- **Not** use it to locate, follow, monitor, or surveil **any person** without their knowledge and consent.
- Comply with all **laws in your country/region**, including privacy, stalking, and surveillance laws.

Tracking a person without consent is illegal in many places and is **strictly not a supported use.**
If a tracker is lost or stolen, use the location with the **police** — do not confront anyone yourself.

## Privacy and data storage in the Japanese edition

- The Android app stores history and Google sign-in tokens on your device. It needs no developer-operated server. The optional web app stores data on your own server.
- The app contacts Google to retrieve Find Hub reports. If you enable Drive backup, the app copies history to your chosen destination. Removing the Android app deletes its local data and leaves your Drive files intact.
- Leaflet 1.9.4 is bundled locally. The map requests tiles for the visible area from Google by default, or from the provider you choose. The other providers are OpenStreetMap and Esri.
- To show an address, the app sends the selected tag's latest known coordinates to Nominatim. Opening directions sends the destination to Google Maps. Check the recipient before sharing a location or exporting history.
- Android contacts GitHub for Japanese release checks and APK downloads. There is no automatic import of changes from the original project.

## Open-source & attribution

- The Japanese edition is a derivative of [Tag Tracker](https://github.com/Shekh-Muhsen/tag-tracker). Each release links to its corresponding source.
- [Leaflet](https://leafletjs.com/) is distributed under the [BSD 2-Clause License](web/static/leaflet/LICENSE).
- Tag Tracker is licensed under the **GNU GPL v3.0** (see `LICENSE`).
- It builds on **GoogleFindMyTools** by Leon Böttger, also GPL-3.0. Full credit and thanks to that project.
- Because it is GPL, you are free to inspect, modify, and share the source. If you distribute it, you must
  keep it under GPL and provide the source.

## Contact
Questions or takedown requests: <add your contact email here>.
