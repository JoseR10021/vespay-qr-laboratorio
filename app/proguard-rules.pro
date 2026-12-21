# Room's generated implementation and bundled ML Kit consumer rules are included by Gradle.
-keep class ve.cobrolab.app.PaymentDatabase_Impl { *; }
-keep class ve.cobrolab.app.PaymentEntry { *; }
-keep class ve.cobrolab.app.UsedPayment { *; }
-keep class ve.cobrolab.app.PaymentDao_Impl { *; }
# Persisted names in Room and preferences.
-keepclassmembers enum ve.cobrolab.app.BankEngine$Bank { *; }
-keepclassmembers enum ve.cobrolab.app.PaymentNotice$Origin { *; }
