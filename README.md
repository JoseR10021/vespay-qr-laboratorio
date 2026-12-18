# vespay-qr-laboratorio

Repositorio temporal autorizado para CobroLab. El proyecto VesPay no se desarrolla aquí por ahora.

# CobroLab 0.1.0 — Laboratorio Android

Prototipo independiente para comparar un comprobante con el SMS de Pago Móvil recibido en el teléfono del comercio. **No confirma abonos bancarios ni inicia o transfiere dinero.** Solo para pruebas voluntarias; no publicar en Google Play sin revisión de su política sobre SMS.

## Cómo probar
1. Instalar el APK de laboratorio; confirmar que es el archivo entregado y comprobar su SHA-256 si está disponible. Si Android solicita permiso para instalar una aplicación externa, concederlo exclusivamente al instalador utilizado y revocarlo después.
2. Elegir el banco receptor. Confirmar con el banco o con un SMS de operación conciliada el remitente real, guardarlo. BDV (2661/2662), Banesco (823) y Mercantil (500) son candidatos, no remitentes autenticados. Para Bancaribe no se precarga el 22741 porque se conoce como canal de envío, no como remitente de recepción; el patrón es experimental.
3. Activar voluntariamente la recepción de SMS; la app solo procesa nuevos mensajes del remitente configurado, no el historial. No hace falta introducir credenciales.
4. Recibir un Pago Móvil real de importe pequeño voluntario, comprobarlo en el banco receptor de forma independiente y escoger el comprobante del pagador para lectura OCR local.
5. Revisar monto, referencia completa y fecha extraídos; corregirlos si es necesario. Pulsar Comparar. Solo si los tres campos coinciden exactamente con un SMS capturado se muestra una corroboración. Una notificación no acredita por sí sola el abono; verificar los movimientos bancarios siempre.
6. Si el SMS no se reconoce, compártase el diagnóstico anónimo. Para incorporar plantillas, proporcionar un texto anonimizado del SMS y remitente observado, evitando nombres, teléfonos, referencias reales, códigos y credenciales.
7. Probar también el modo ficticio sin permiso SMS. Los ejemplos no se guardan como capturas reales ni se consideran pagos.

## Privacidad
- No se solicita acceso a SMS históricos, envío de SMS, contactos, llamadas, Internet ni ubicación. El OCR ML Kit viene incorporado en el APK.
- Se descarta el contenido de mensajes fuera del perfil; únicamente se guardan campos de pago reconocidos de forma privada en almacenamiento Android, hasta 50 registros. No hay servidor ni envío automático; la exportación explícita de diagnóstico no contiene importes, referencias o texto.
- Desactivar la recepción al finalizar, borrar los registros y revocar el permiso SMS desde Ajustes. Los SMS pueden ser falsificados o retrasados, y los formatos pueden cambiar. No se debe utilizar como cobro definitivo en producción.
- Los datos de prueba incluidos son ficticios.

## Compilación
GitHub Actions ejecuta Java 17, Gradle 8.9, Android SDK 35, pruebas unitarias, compilación debug, comprobación de firma y permisos. Para compilar localmente en un entorno Android SDK: `gradle :app:testDebugUnitTest :app:assembleDebug`.
