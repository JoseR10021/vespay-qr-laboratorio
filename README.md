# CuadraYA 0.30.0 — integración QA de detección local

Android nativo Java 17 (base existente), minSdk 26, targetSdk 35, CameraX y ML Kit OCR.
Paquete ve.cobrolab.app. No se conecta a entidades bancarias, no mueve dinero
y no certifica que los fondos hayan sido abonados. El código de comparación
manual y cámara de la versión 0.29.0 se conserva; véase MANUAL-0.29.md
para ese flujo histórico (sus declaraciones de permisos se aplicaban a 0.29).

## Modalidades de compilación

- **manual**: cámara/OCR y SMS aportado por el usuario. No contiene servicio de
  escucha, receptor SMS ni sus permisos. Puede probar Room y el bloqueo local.
- **automatic**: modo manual más NotificationListenerService, consentimiento
  explícito, escucha filtrada y Room. Sin READ_SMS ni RECEIVE_SMS.
- **smsReview**: añade recepción de SMS nuevos, opcional y con permiso de Android.
  No lee la bandeja de entrada. Es una variante de laboratorio que requiere
  revisar la política aplicable y utilizar una distribución autorizada.

No desactivar Play Protect ni instalar si el sistema bloquea el APK.
Un APK compilado no implica revisión/aprobación de Play. Android puede restringir
el acceso a notificaciones de aplicaciones instaladas por ciertos mecanismos.

## Configuración y flujo

1. Banco receptor: selecciona tu banco. En una variante automática, entra en
   Configurar detección automática. Lee el consentimiento explícito.
2. Concede acceso a notificaciones si Android lo permite. Si el dispositivo
   bloquea este acceso, conserva el modo manual. El permiso directo de SMS solo
   se presenta en smsReview y exige consentimiento adicional.
3. Configura el origen: remitente exacto conocido o aplicación bancaria
   reconocida, instalada desde Google Play y aprobada por el comerciante.
   Se guarda una huella de su certificado; no se confía en un nombre escrito
   en el texto. Las fuentes permanecen configuradas al cambiar de banco.
4. Si el servicio se suspende, revisa los ajustes normales de batería/inicio
   automático del fabricante. No es requisito para el modo manual.
5. Pulsa Probar: genera datos ficticios en un Room **en memoria**, prueba
   inserción, duplicado, conciliación y bloqueo; no crea pagos reales.
6. Espera un aviso real de recepción. Comprueba Pagos recibidos. Escanea el
   comprobante del cliente. El paso 2 verifica historial y referencia usada
   antes de abrir el paso 3. La escucha automática busca en los pagos guardados.
7. Si no encuentra, reintenta cada 3 s durante aproximadamente 15 s mientras
   la operación sigue abierta. Hay aviso local genérico opcional si la app queda en segundo plano y el sistema permite notificaciones (sin datos bancarios). Puede iniciar una búsqueda nueva o usar el SMS
   manual. La app muestra el resultado y los detalles. Comprueba el saldo en el banco.

La coincidencia automática exige referencia exacta, céntimos exactos, banco
receptor reconocido en OCR, fecha/hora dentro de la ventana (15 minutos por
defecto) y ausencia de contradicción de teléfono si ambos lo tienen. Una
referencia parcial de ocho o más dígitos se presenta para revisión, nunca
consume automáticamente. El importe diferente o conflicto no confirma.
La hora se interpreta en America/Caracas. Los avisos manuales nunca se usan
como origen automático; se guardan sus datos solo si el historial está activo.

## Orígenes y formatos

BankSources contiene un catálogo explícito (10 paquetes de apps bancarias);
los demás bancos del catálogo se conservan para comparación manual y remitentes
configurados. Remitentes iniciales facilitados por el usuario: BDV 2662,
Banesco 823, Mercantil 500. No se inventan los restantes. Los paquetes
reconocidos han de corresponder a una app de Play y su firma se registra
al aprobarla; es un control de origen, no una certificación bancaria.
Para avisos SMS por notificación solamente se acepta el paquete de mensajería
predeterminado si está reconocido y un remitente individual con URI tel:
coincidente; títulos/nombres visibles no bastan. Android y cada app de
mensajería pueden omitir esos metadatos. El receptor directo es alternativo.

BankParserCatalog centraliza un perfil versionado por banco. IncomingSmsFilter y BankEngine reutilizan las reglas legadas para BDV,
Banesco, Mercantil y Bancaribe, más formatos genéricos conservadores para las
27 instituciones. Se añadió recepción de transferencias y depósitos.
Los ejemplos son **ficticios**, no validaciones de formatos reales de cada banco.
En mensajes que no se interpretan, se conserva un marcador y hash sin texto
crudo, solo si parecen una recepción bancaria. No se guardan OTP, notificaciones
personales, SMS completos o credenciales.

## Persistencia y protección

Room payments: referencia/banco únicos, hash de texto indexado (deduplicación de cinco minutos), monto en céntimos,
fecha/hora, origen, estado recibido/conciliado/sin interpretar/conflicto,
banco pagador si reconocido y datos de identidad limitados. La transacción
de conciliación registra una huella de uso antes de consumir el pago.
Se conservan los hashes de referencias usadas y el ReceiptLedger de 0.29
aunque se borre la lista. Retención de datos detallados: 30 días por defecto,
configurable 1–90, limpieza al abrir/recibir y trabajo periódico de Android.
El listado muestra el día de Venezuela y búsqueda local.
Android concede acceso de notificaciones amplio; solo se almacenan datos
de pagos de fuentes seleccionadas. No se pide INTERNET, acceso a contactos,
accesibilidad ni lectura de la bandeja SMS. No hay servidor ni backup.
Incluso con origen configurado, un SMS puede ser suplantado. Verificar fondos
en el banco sigue siendo indispensable.

El listener es administrado por Android; se solicita rebind cuando el permiso
está concedido, al reconectar y al reiniciar. El heartbeat muestra conexión y
último evento bancario procesable, no actividad personal. No se añade FGS
artificial: no garantiza entrega y su tipo/distribución requiere evaluación.
La app no lee retrospectivamente el historial de notificaciones.

## Verificación

81 ejemplos sintéticos (tres tipos por cada uno de los 27 bancos), más pruebas
de formatos previos, filtros de seguridad, comparación, referencias usadas,
origen permitido, importación de SMS, cámara/estructura y duplicados.

En Android de laboratorio, primero prueba la configuración, luego un aviso
real de prueba autorizado (banco y remitente configurados). Intenta escanear
dos veces el mismo recibo (bloqueo rojo en paso 2). Comprueba variaciones de
monto, tiempo y referencia. Tras reiniciar, comprueba el estado del listener.

Prueba NEGATIVA de notificación con ADB (el origen com.android.shell no está
autorizado y no debe crear ningún pago):
```sh
adb shell cmd notification post -t "CuadraYA QA" cuad_test "BDV: Pago móvil recibido Bs. 10,00 el 15/01/2026 10:20 Ref: 000000123456"
```
La prueba positiva de código/Room es el botón Probar. No simules mensajes desde
un remitente verdadero para evadir la comprobación de origen. Se requieren
avisos reales de prueba para validar la entrega y plantillas de cada banco.

## Build y firma

JDK 17, Android SDK 35/build-tools 35.0.0, Gradle 8.9 (la base no contiene
wrapper); si has generado el wrapper puedes utilizar ./gradlew en su lugar.

```sh
gradle :app:testManualDebugUnitTest :app:assembleManualDebug
gradle :app:testAutomaticDebugUnitTest :app:assembleAutomaticDebug
gradle :app:testSmsReviewDebugUnitTest :app:assembleSmsReviewDebug
gradle :app:assembleAutomaticRelease :app:bundleAutomaticRelease
```
Release tiene debuggable=false y R8. Android Studio: abrir proyecto,
Build > Generate Signed Bundle / APK, seleccionar la variante autorizada,
usar el almacén de claves de producción del propietario, guardar las claves
fuera de Git y verificar con apksigner verify --verbose --print-certs.
Para distribuir actualizaciones con el mismo applicationId debe utilizarse
la firma correspondiente o el mecanismo Play App Signing. La clave QA es
distinta de producción. Antes de publicar smsReview, comprobar la excepción
de verificación de transacciones financieras y declarar el uso de SMS; no
implica aprobación automática. Revisar también consentimiento y datos de
notificaciones.

Documentación oficial:
- https://developer.android.com/reference/android/service/notification/NotificationListenerService
- https://developer.android.com/reference/androidx/core/app/NotificationCompat.MessagingStyle
- https://support.google.com/googleplay/android-developer/answer/10208820
- https://developer.android.com/studio/publish/app-signing
