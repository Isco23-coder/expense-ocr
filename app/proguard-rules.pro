# ML Kit, Room and Coil ship their own consumer rules.

# PdfBox: JPEG 2000 pictures are optional and not needed to read text.
-dontwarn com.gemalto.jp2.**
# The PDF reader builds parts of itself by name (security handlers, fonts); keep it whole.
-keep class com.tom_roush.** { *; }

# The Thai reader's engine is called from native code by name.
-keep class ai.onnxruntime.** { *; }
