# CuadraYA 0.32.0 — piloto Venezuela: comparación detallada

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

1. Elige el banco receptor.
2. Pulsa **Activar / configurar detección automática** y acepta el consentimiento.
   Android mostrará su pantalla de acceso a notificaciones. Autoriza CuadraYA
   solo si el sistema lo permite; si no, usa el modo manual. Al volver, pulsa
   **Empezar a comparar**. No se piden números de remitente ni una aprobación
   separada de cada app bancaria. Una actualización de 0.30 pide de nuevo el
   consentimiento porque cambió el tratamiento de avisos de origen desconocido.
3. Recibe avisos reales y revisa **Pagos recibidos**. Escanea un comprobante.
   La aplicación intenta conciliar automáticamente durante unos segundos;
   **Comparar SMS manualmente** conserva el flujo de búsqueda, compartir y pegar
   en la misma APK. Puede elegirse antes de escanear o mientras espera.
4. Si el remitente es desconocido, solo un aviso completo que identifica el
   banco receptor por su contenido puede aparecer como **POR REVISAR**.
   Comprueba el movimiento en el banco; una coincidencia textual no autentica
   el SMS. Un aviso verificado posterior puede resolver la revisión sin que
   el aviso anterior haya reservado la referencia.
5. La alerta roja del paso 2, el registro de comprobantes leídos y la barrera
   de referencias usadas siguen activos en ambos modos.
6. Opcional: Probar detección local usa datos ficticios en Room temporal
   (no crea pagos reales); retención, batería y avisos tardíos están en Ajustes
   avanzados y no son necesarios para empezar.

La coincidencia automática exige referencia exacta, céntimos exactos, banco
receptor reconocido en OCR, fecha/hora dentro de la ventana (15 minutos por
defecto) y ausencia de contradicción de teléfono si ambos lo tienen. Una
referencia parcial de ocho o más dígitos se presenta para revisión, nunca
consume automáticamente. El importe diferente o conflicto no confirma.
Cada comparación automática muestra los seis criterios, ambos valores
independientes y su estado. Si existe un aviso recibido de origen reconocido
pero no conciliable (importe, tiempo, referencia parcial o teléfono), se
muestra el detalle sin consumir ni registrar una conciliación. Si falta un
aviso comparable, no se inventan los datos ni se dibuja una coincidencia.
La hora se interpreta en America/Caracas. Los avisos manuales nunca se usan
como origen automático; se guardan sus datos solo si el historial está activo.

## Orígenes y formatos

BankSources contiene un catálogo explícito (10 paquetes de apps bancarias)
y conjuntos de remitentes exactos por banco. Se conservan las tres referencias
iniciales comprobadas por el proyecto (BDV 2662, Banesco 823, Mercantil 500);
no se agregan números no validados como si fueran oficiales. Las colecciones
permiten varios remitentes por banco sin cambiar la interface; un número
nuevo nunca se autoriza por sí solo ni se aprende por texto.

La escucha está limitada al banco elegido. Una app bancaria catalogada debe
estar instalada desde Play y su firma se fija localmente la primera vez bajo
el consentimiento general; posteriores cambios de firma se rechazan.
Esto es control de procedencia por paquete/instalador/firma local y no es
autenticación independiente del banco. Para los avisos SMS por notificación,
se acepta exclusivamente una app de mensajería predeterminada reconocida.
Una URI individual tel: que coincida exactamente con el catálogo permite
conciliación de avisos. Cuando faltan metadatos de remitente o el origen
es nuevo, solo se registra una revisión si el texto identifica explícitamente
el banco elegido y se extrae una única recepción con monto, referencia, fecha
y hora. Nunca se usa el título de la conversación para autenticar un SMS.
No se inspeccionan conversaciones de otras apps ni se envían datos.
El receptor directo de SMS conserva estas restricciones.

BankParserCatalog centraliza un perfil versionado por banco. IncomingSmsFilter y BankEngine reutilizan las reglas legadas para BDV,
Banesco, Mercantil y Bancaribe, más formatos genéricos conservadores para las
27 instituciones. Se añadió recepción de transferencias y depósitos.
Los ejemplos son **ficticios**, no validaciones de formatos reales de cada banco.
En mensajes que no se interpretan, se conserva un marcador y hash sin texto
crudo, solo si parecen una recepción bancaria. No se guardan OTP, notificaciones
personales, SMS completos o credenciales.

## Persistencia y protección

Room payments: referencia/banco únicos, hash de texto indexado (deduplicación de cinco minutos), monto en céntimos,
fecha/hora, origen, estado recibido/conciliado/sin interpretar/conflicto/por revisar,
banco pagador si reconocido y datos de identidad limitados. La transacción
de conciliación registra una huella de uso antes de consumir el pago.
Se conservan los hashes de referencias usadas y el ReceiptLedger de 0.29
aunque se borre la lista. Un aviso no verificado conserva un hash de la
referencia, sus últimos cuatro dígitos, banco, importe y fecha/hora, sin SMS
completo, sin teléfono y sin ocupar la columna UNIQUE de referencias normales.
Los SMS pendientes de 0.30 que pudieron usar números configurados se migran
a revisión sin borrar registros de referencias utilizadas. Retención de datos detallados: 30 días por defecto,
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
real de prueba autorizado del banco elegido; verifica que no se pide número. Intenta escanear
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
