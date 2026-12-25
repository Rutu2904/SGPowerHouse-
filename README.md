# SG Power House, Karanjivane

This is source code. No compiled APK is included, and it has not been compiled or tested yet.

## Get the APK with GitHub (easiest)
1. Create a **private** GitHub repository (it will hold the signing key).
2. Unzip, then push everything, including the hidden `.github` folder. GitHub Desktop does this well.
3. Open Actions > Build APK. Wait for the green tick.
4. Download the `SGPowerHouse-apk` artifact and unzip it.
5. Copy the APK to the phone, open it, and allow "Install unknown apps" for that file app.

If the build fails, copy the first red error lines and send them to your helper.

## Or use Android Studio
Open the folder, let Gradle sync, then run `LogicTest`.
Use Build > Select Build Variant > release, then Build > Build APK(s).
The APK is in `app/build/outputs/apk/release/`.

Keep `app/sg.p12` safe. Updates must be signed with the same key.

## Backup file (Android 11 to 15)
- First use: Backup > Create backup file > Documents/SGPowerHouse (make the folder in the picker).
- The system file picker gives the app access to that one file, so no storage permission is needed.
- The app saves that access (persistable permission), so it survives restarts.
- Access is lost after uninstall, Clear Data, or moving or deleting the file. Link it again.
- New phone: first copy the JSON file to it (USB, Bluetooth or pen drive), install, then tap Link existing file.
- A file on the same phone does not protect against loss or damage. Copy it elsewhere every week.

## Safety of saving
The app writes a private copy first, then overwrites your file and reads it back to check it.
Android's file picker access cannot guarantee a truly atomic overwrite, so a power cut during a save
could damage the linked file. The data inside the app stays safe. Keep exported copies too.
If that happens, create a new backup file from the app.

## Rules used
- Expired: before today. Expiring Today: today. Expiring Soon: tomorrow to today + 7 (3 or 15 can be chosen).
- The Active count includes everyone not expired; list labels show Today and Soon separately.
- Plans add calendar months, not fixed days.
- Total Admissions includes deleted members.
