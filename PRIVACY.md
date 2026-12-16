# FreeRoots privacy policy

**Effective 16 December 2026**

FreeRoots does not require an account, display advertisements or include analytics or a first-party backend. Tree and activity records, photos, downloaded maps, and preferences reside in app-private storage. Android cloud backup and Android 12+ device transfer exclude the inventory and preferences.

Location is requested while using the app and on demand. Precise GPS is required for a native GPS fix. Coordinate fields may be filled manually. The app does not start background location collection. A captured fix can be saved in a planting record. The microphone permission enables user-initiated audio notes attached to journal entries. The notification permission enables local reminders and can be disabled through Android settings. The app delegates capture to the device's camera activity and receives the selected image through a temporary private URI. Imported photographs are re-encoded locally and original EXIF metadata is excluded from the stored image.

OpenFreeMap is activated by the user. Requests reveal the IP address and requested tile identifiers, which can reveal the area displayed or downloaded. Inventory markers are drawn locally. GBIF queries send the scientific-name search entered by the user. If an HTTPS routing endpoint is configured and explicitly selected, it receives the selected origin, waypoints, and travel profile. BRouter on the device receives the route through an Android service. Opening external navigation shares the destination with the chosen app. Provider data retention follows each provider's policy.

Export and backup are initiated through Android's document picker or share sheet. The chosen destination may be a remote service. Review the coordinate and notes options before exporting. Full backups include inventory coordinates and can include photos. Backups may be encrypted with a password selected by the user. FreeRoots does not retain that password after the operation.

Erasing local app data from Settings or Android removes the inventory, settings, and app-private media. Previously exported files are controlled by the user and destination. Source code and provider references are available in this repository. Send privacy reports through the repository's issue or security reporting channel without including private coordinates or photographs.

[OpenFreeMap privacy policy](https://openfreemap.org/privacy/) · [GBIF privacy policy](https://www.gbif.org/privacy)
