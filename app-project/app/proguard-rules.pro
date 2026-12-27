# Awaz Parwaz release R8 / ProGuard rules
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.awazparwaz.app.data.Airport { *; }
-keep class com.awazparwaz.app.sim.AircraftType { *; }
-keep class com.awazparwaz.app.sim.FlightState { *; }
-dontwarn com.google.firebase.**
-dontwarn kotlinx.coroutines.**
