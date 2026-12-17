# MediaPipe (necessário se você ativar o R8 em release)
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-keep class com.google.protobuf.** { *; }
