# Added to the app's own rules in the uiTest build only. The release build does not have these, so
# nothing here may be something the app itself needs: that belongs in proguard-rules.pro, where the
# release gets it too.

# Libraries the tests share with the app. Android leaves what the app already has out of the tests,
# so the test runner and Compose's test tools call the app's copies, which R8 has cut down to what
# the app uses. They keep their names too: R8 does not tell the tests about every name it changes, such
# as Kotlin's functions for the defaults of an interface.
-keep class androidx.activity.** { *; }
-keep class androidx.collection.** { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class androidx.core.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.savedstate.** { *; }
-keep class androidx.tracing.** { *; }
-keep class com.google.common.util.concurrent.ListenableFuture { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }

# What the tests themselves call: they write a design to import, read the saved one, and print.
-keep,allowobfuscation class com.gindin.graincraft.core.design.** { *; }
-keep,allowobfuscation class com.gindin.graincraft.core.units.** { *; }
-keep,allowobfuscation class com.gindin.graincraft.app.platform.** { *; }
