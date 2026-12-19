# vespay-qr-laboratorio

Repositorio temporal autorizado para CobroLab, separado de VesPay.

# CobroLab 0.4.0 — Laboratorio Android sin acceso SMS

Esta versión elimina completamente la recepción automática de SMS y no la sustituye por lectura de notificaciones, accesibilidad ni otros permisos de acceso sensible. Se mantiene la comparación voluntaria de textos y el OCR local. **No confirma abonos bancarios ni inicia o transfiere dinero.** Solo para pruebas.

## Cómo probar
1. Instalar el APK de laboratorio únicamente si Android lo permite; **mantener Play Protect activado**. Si existe una advertencia de seguridad o bloqueo, detener la instalación y avisar al desarrollador.
2. Elegir el banco receptor; la lista opcional de remitentes es informativa (no verifica el origen). BDV 2661/2662, Banesco 823 y Mercantil 500 son candidatos. En Bancaribe el remitente está pendiente: su 22741 es un canal de envío, no un remitente confirmado. Plantilla Bancaribe experimental.
3. Probar primero el ejemplo ficticio con cada banco.
4. Si el propietario desea probar un pago real, comprobarlo independientemente en el banco receptor.
5. Tocar **Tomar fotografía** para abrir la cámara desde CobroLab y volver automáticamente al OCR local; o **Importar imagen** para elegir una captura. Revisar los campos extraídos y corregir únicamente lo que consta en el comprobante. Se identifica el banco emisor explícito o por encabezado textual (orientativo), no se infiere que sea el receptor.
6. Tocar **Abrir mensajes SMS**, localizar el aviso en la app de Mensajes (la referencia y los remitentes candidatos se muestran como guía), copiar únicamente su texto, volver a CobroLab y tocar **Pegar los datos**. También se puede compartir voluntariamente el SMS desde Mensajes. La app no puede preseleccionar o autenticar el mensaje. Nunca compartir códigos de seguridad.
7. Tocar **Comparar**. Se comparan banco receptor (solo si consta por separado), monto, referencia completa, fecha, hora exacta al minuto y teléfono del pagador (solo si ambas fuentes lo identifican). Los criterios ausentes o ambiguos son No comparable. El banco emisor es informativo y puede ser diferente. Una coincidencia de textos compartidos **no confirma el abono ni el origen del mensaje**.
8. Enviar el diagnóstico anónimo, si se desea. No contiene importes, referencias, números personales ni texto SMS. Para nuevos formatos, facilitar ejemplos anonimizados voluntarios.
9. Limpiar los datos de la pantalla.

## Privacidad
- No se solicita acceso a SMS, notificaciones, accesibilidad, contactos, llamadas, Internet ni ubicación. Se usa la cámara del dispositivo mediante un Intent explícito; la fotografía temporal se elimina tras el OCR o al cancelar. No se guarda en una galería desde CobroLab. El OCR ML Kit viene incorporado en el APK.
- Solo se procesa la imagen elegida por el usuario y el texto que el usuario pega o comparte. El portapapeles se consulta únicamente al tocar Pegar los datos en primer plano; no se monitoriza ni se consultan los SMS. Se descartan textos compartidos que no se reconocen como un aviso de pago válido. No se guarda ningún historial de pagos ni el texto de un SMS; las preferencias locales guardan solamente el perfil de banco y sus remitentes de referencia.
- No hay servidor ni envío automático. El formato de un SMS puede ser suplantado, y los formatos cambian. Confirmar los movimientos en el banco antes de entregar un producto o servicio.
- La automatización de SMS requiere revisión de las políticas de la distribución oficial y autorización; no se intenta eludir la protección del dispositivo.

## Compilación
GitHub Actions ejecuta Java 17, Gradle 8.9, Android SDK 35, pruebas unitarias, compilación debug y verificación de firma, permisos y componentes. Para compilar localmente: `gradle :app:testDebugUnitTest :app:assembleDebug`.
