-keepattributes *Annotation*
-dontwarn org.conscrypt.**

# Glance resolves updateAll() targets by the runtime widget class. R8 can merge
# sibling classes and send one widget's content to the others after a refresh.
-keep class com.circadiano.app.widget.* extends androidx.glance.appwidget.GlanceAppWidget
