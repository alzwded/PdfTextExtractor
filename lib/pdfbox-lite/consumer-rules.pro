# Preserve font loading dynamic reflection inside PDFBox CMap & Font resources
-keepclassmembers class alzwded.pdfbox.lite.pdmodel.font.** {
    public <init>(...);
}

-keepclassmembers class alzwded.pdfbox.lite.pdmodel.font.cmap.** {
    public <init>(...);
}

# Strip unused internal logger calls to keep binary size lean
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
}
