# Keep Firestore models and enums
-keepattributes *Annotation*
-keepclassmembers class com.example.data.model.** { *; }

# Keep WebRTC native bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
