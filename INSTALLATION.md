# 📱 Installation Guide - Netis Router Controller

## Prerequisites
- Android Studio Ladybug (2024.2.1) or newer
- JDK 17 or higher
- Android device with API 26+ (Android 8.0 Oreo or newer)
- Physical access to Netis WF2409E router on the same local network

## Step-by-Step Installation

### 1. Open Project in Android Studio
```bash
# Navigate to the project directory
cd "D:\AGENTS PROJECTS\APPS\wifi router"

# Open in Android Studio
# File -> Open -> Select the "wifi router" folder
```

### 2. Sync Gradle Files
- Wait for Android Studio to automatically sync Gradle files
- If prompted, click "Sync Now" or "Install Missing SDKs"
- Ensure all dependencies are downloaded successfully

### 3. Connect Your Android Device
- Enable **Developer Options** on your Android device:
  - Go to Settings -> About Phone
  - Tap "Build Number" 7 times
- Enable **USB Debugging**:
  - Go to Settings -> Developer Options
  - Enable "USB Debugging"
- Connect device via USB cable
- Authorize the computer on your device when prompted

### 4. Build and Run
- In Android Studio, select your device from the device dropdown
- Click the green **Run** button (or press `Shift + F10`)
- Wait for the build to complete (first build may take 2-3 minutes)
- The app will automatically install and launch on your device

### 5. Initial Setup
1. **Connect to Router Wi-Fi**: Ensure your phone is connected to the Netis WF2409E Wi-Fi network
2. **Login Screen**: The app will display the login screen
3. **Enter Credentials**:
   - **Router IP**: `192.168.1.1` (default for Netis WF2409E)
   - **Username**: `admin` (default)
   - **Password**: Your router's admin password
4. **Login**: Tap the "Login" button
5. **Dashboard**: You should now see the main dashboard with router information

### 6. Verify Functionality
- **Dashboard**: Check router health indicators (CPU, RAM, Temperature)
- **Devices Tab**: View all connected devices
- **Block/Unblock**: Test blocking a device by tapping the "Block" button
- **Settings Tab**: View router model and firmware information

## Troubleshooting

### "Login Failed" Error
- Verify the router IP address (check your router's label or manual)
- Ensure your phone is connected to the router's Wi-Fi network
- Double-check username and password
- Try accessing `http://192.168.1.1` in a browser to verify credentials

### "No Internet Connection" Warning
- The app requires local network access to the router
- Ensure you're connected to the router's Wi-Fi (not mobile data)
- Check if the router is powered on and functioning

### Build Errors
- Clean the project: Build -> Clean Project
- Invalidate caches: File -> Invalidate Caches / Restart
- Delete `.gradle` and `build` folders, then sync again

### App Crashes on Launch
- Check Android Studio Logcat for error messages
- Ensure device API level is 26+ (Android 8.0+)
- Verify all permissions are granted in Android Settings

## Building Release APK

To generate a signed release APK:

1. **Generate Keystore**:
```bash
keytool -genkey -v -keystore release-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias my-key-alias
```

2. **Configure Signing** in `app/build.gradle.kts`:
```kotlin
android {
    signingConfigs {
        create("release") {
            storeFile = file("release-key.jks")
            storePassword = "your_password"
            keyAlias = "my-key-alias"
            keyPassword = "your_password"
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
```

3. **Build APK**:
```bash
./gradlew assembleRelease
```

4. **Locate APK**:
   - Path: `app/build/outputs/apk/release/app-release.apk`

## Security Notes

- **Never share your router credentials**
- **Keep the app updated** to the latest version
- **Use strong passwords** for both router admin and Wi-Fi
- **Enable WPA3** if supported by your router
- **Disable remote management** on the router (if not needed)

## Support

For issues or questions:
- Check the `PROGRESS.md` file for current project status
- Review `API_REFERENCE.md` for technical details
- Use the "Learn Mode" in developer settings to debug API issues

---

**Last Updated**: December 27, 2026
**Compatible Firmware**: WF2409E-V4.0.1.4296
