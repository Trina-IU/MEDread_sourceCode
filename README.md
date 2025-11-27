# MedRead - Medication Management App

An Android application for scanning prescriptions, managing medications, and scheduling reminders.

## Setup Instructions

1. Clone the repository
2. Set up Firebase:
   - Create a new Firebase project
   - Add an Android app to your Firebase project
   - Download the `google-services.json` file
   - Place it in the `app/` directory
   - Note: The actual `google-services.json` file is not included in the repository for security reasons
   - Use `google-services.template.json` as a reference for the required configuration

3. Build and run the project:
   - Open the project in Android Studio
   - Sync Gradle files
   - Run the app on an emulator or physical device

## Security Guidelines

- Never commit sensitive information to the repository
- Keep your `google-services.json` file secure and do not share it publicly
- Use the template configuration file (`google-services.template.json`) for reference
- Follow Firebase security best practices for your database rules

## Features

- Prescription scanning using ML Kit
- Medication scheduling and reminders
- Firebase Realtime Database integration
- User authentication
- Medication history tracking

## Dependencies

- Firebase Authentication
- Firebase Realtime Database
- ML Kit for text recognition
- OpenCV for image processing
- Android CameraX
- WorkManager for background tasks

## Building the APK

To build the debug APK:
- **File**: `app/build/outputs/apk/debug/MedRead-debug.apk`
- Build using Android Studio or run `./gradlew assembleDebug` from the command line

## MEDread