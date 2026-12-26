# R8 defaults are enough except ML Kit: its components are looked up by class at run time,
# and R8 merging them made the barcode scanner crash on start (1.39).
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_code_scanner.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
