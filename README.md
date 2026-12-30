# ![MediTrak icon](docs/images/MediTrak_icon_32x32.webp) MediTrak
An Android app that helps you keep track of your medications.

## About

MediTrak is an Android application designed to make it easier for users to keep track of their medications and to help them remember to take them. It offers the ability to add medications for multpile patients, set medication reminders on a variety of intervals, and take notes on a medication to record any adverse effects if might cause. All user data is stored locally is not share with either the developer or any other third party.

## Requirements

- Android 10+

## Installation

[<img src="https://github.com/machiav3lli/oandbackupx/blob/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" height="90" alt="Get it on GitHub"/>](https://github.com/AdamGuidarini/MediTrak/releases)
[<img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" height="90" alt="Get it on IzzyOnDroid"/>](https://apt.izzysoft.de/fdroid/index/apk/projects.medicationtracker)
<!-- [<img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/images/generic/en_badge_web_generic.png' height="90"/></a>](https://play.google.com/store/apps/details?id=projects.medicationtracker&hl=en&pli=1) -->

### GitHub

- The latest releases can be found here: [releases](https://github.com/AdamGuidarini/MediTrak/releases). You may need to enable downloading apps from unknown sources to install it.
- You can also use the app [Obtainium](https://github.com/ImranR98/Obtainium) or others like it to automatically update to the newest release on GitHub.

### F-Droid

Thanks to [IzzySoft](https://github.com/IzzySoft), this app is available in the [IzzyOnDroid](https://apt.izzysoft.de/fdroid/) F-Droid repository [here](https://apt.izzysoft.de/fdroid/index/apk/projects.medicationtracker/).

##### Adding the repository to the F-Droid App

- Download [F-Droid](https://f-droid.org/) (if not already installed)

- Navigate to "Settings"
- Under the "My Apps" section, select "Repositories"
- Click on the "+" button
- Copy the following URL: https://apt.izzysoft.de/fdroid/repo?fingerprint=3BF0D6ABFEAE2F401707B6D966BE743BF0EEE49C2561B9BA39073711F628937A
- After that, you should be able to find it by searching for "MediTrak"

#### Droid-ify

Alternatively, the app Droid-ify includes the base repository for F-Droid as well as the IzzyOnDroid repository by default and can be downloaded here: https://github.com/Droid-ify/client/releases

## Building Locally

### Prerequisites

- JDK 21 (or JDK 17+)
- Android SDK (API Level 36, NDK 28+, CMake 3.22+)

### Option 1: Standard Gradle Build

Build directly using Gradle or by opening the project in Android Studio:

```bash
# Debug APK
./gradlew assembleDebug

# Unsigned Release APK
./gradlew assembleRelease
```

### Option 2: Containerized Build (Podman)

Build in an isolated container without installing the Android SDK locally ([Podman](https://podman.io/) required):

```bash
# Debug Build
.build/build.sh

# Unsigned Release Build
.build/build.sh --release

# Signed Release Build
export KEYSTORE_PATH="/path/to/your/keystore.jks"
export KEY_ALIAS="your_key_alias"
.build/build.sh --release --sign
```
*(You will be prompted for your keystore password interactively)*

Compiled APK will be output to `app/build/outputs/apk/[release/debug]` with both options.

## Languages
 - **English** (Default)
 - Dutch by [ruditimmermans](https://github.com/ruditimmermans)<sup>1,2</sup>
 - German by [uDEV2019](https://github.com/uDEV2019)<sup>1,2</sup>
 - Italian<sup>4</sup>
 - Spanish by [zaovb](https://github.com/zaovb)<sup>1,3</sup>
 - Turkish by [mikropsoft](https://github.com/mikropsoft)<sup>1,2</sup>
 - Arabic by [nemoXdev](https://github.com/nemoXdev)<sup>1</sup>

<ol style="font-size: 0.8em;">
<li> Translated by native speaker.</li>
<li> Additional translations provided by non-native speaker through a machine translator.</li>
<li> Additional translations provided by non-native speaker.</li>
<li> Translated by a non-native speaker.</li>
</ol>

### Contributing Translations

If you'd like to crontribute to a translation or see at translation error:

- You can add a or profread a translation on the Crowdin page: https://crowdin.com/project/meditrak
- Submit a pull request with a new translation XML file, other formats may also work but would require more work.

## Credits
### iconoir
The info, pause, play, and trash icons are all from the iconoir project. You can learn more about the project and find all their icons here: https://iconoir.com/
### Translators
- [ruditimmermans](https://github.com/ruditimmermans) - Dutch
- [uDEV2019](https://github.com/uDEV2019) - German
- [zaovb](https://github.com/zaovb) - Spanish
- [mikropsoft](https://github.com/mikropsoft) - Turkish
- [nemoXdev](https://github.com/nemoXdev) - Arabic
## Screenshots

<div style="display: flex;" align="center">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/01.png?raw=true" width="15%">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/02.png?raw=true" width="15%">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/03.png?raw=true" width="15%">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/04.png?raw=true" width="15%">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/05.png?raw=true" width="15%">
 <img src="https://github.com/AdamGuidarini/MediTrak/blob/main/fastlane/metadata/android/en-US/images/phoneScreenshots/06.png?raw=true" width="15%">
</div>
