# vespay-qr-laboratorio

Repositorio temporal autorizado para CobroLab, separado de VesPay.

# CobroLab 0.7.0 — Laboratorio Android sin acceso SMS

Esta versión elimina completamente la recepción automática de SMS y no la sustituye por lectura de notificaciones, accesibilidad ni otros permisos de acceso sensible. Se mantiene la comparación voluntaria de textos y el OCR local. **No confirma abonos bancarios ni inicia o transfiere dinero.** Solo para pruebas.

## Cómo probar
1. Instalar el APK de laboratorio únicamente si Android lo permite; **mantener Play Protect activado**. Si existe una advertencia de seguridad o bloqueo, detener la instalación y avisar al desarrollador.
2. Elegir una sola vez **Mi banco receptor**: es el banco donde recibes tus pagos. La selección se guarda automáticamente. No se piden números de remitentes SMS ni existe botón Guardar perfil. El formato SMS de Bancaribe sigue siendo experimental.
3. Probar primero el ejemplo ficticio con cada banco.
4. Si el propietario desea probar un pago real, comprobarlo independientemente en el banco receptor.
5. Tocar **Tomar fotografía** para abrir la cámara desde CobroLab y volver automáticamente al OCR local; o **Importar imagen** para elegir una captura. Revisar los campos extraídos y corregir únicamente lo que consta en el comprobante. Se identifica el banco emisor explícito o por encabezado textual (orientativo), no se infiere que sea el receptor.
6. Tocar **Buscar SMS por referencia**. CobroLab prepara la referencia exacta en el portapapeles y solicita al buscador de la app SMS predeterminada que muestre resultados mediante una acción pública de búsqueda, solo cuando esa app la declara. Algunas apps no admiten o ignoran la solicitud: en ese caso se abre Mensajes y se puede pegar la referencia en su lupa. Copiar solamente el aviso recibido del banco receptor, volver a CobroLab y tocar **Pegar los datos**. Nunca compartir códigos de seguridad. El inicio de la acción no garantiza que Mensajes tenga resultados.
7. Tocar **Comparar**. Se comparan banco receptor (solo si consta por separado), monto, referencia completa, fecha, hora exacta al minuto y teléfono del pagador (solo si ambas fuentes lo identifican). Los criterios ausentes o ambiguos son No comparable. El Banco Digital de los Trabajadores (antes Banco Bicentenario) se reconoce en los comprobantes; su SMS real de recepción aún no tiene plantilla verificada. Un banco explícito no catalogado se muestra como texto sin compararlo como identidad confirmada. Los teléfonos parcialmente ocultos se conservan y comparan por los dígitos visibles: una coincidencia parcial nunca equivale a coincidencia completa. El banco emisor es informativo y puede ser diferente. El teléfono del pagador es un dato opcional de comparación y nunca se utiliza para la búsqueda de SMS. Una coincidencia de textos compartidos **no confirma el abono ni el origen del mensaje**.
8. Enviar el diagnóstico anónimo, si se desea. No contiene importes, referencias, números personales ni texto SMS. Para nuevos formatos, facilitar ejemplos anonimizados voluntarios.
9. Limpiar los datos de la pantalla.

## Privacidad
- No se solicita acceso a SMS, notificaciones, accesibilidad, contactos, llamadas, Internet ni ubicación. Se usa la cámara del dispositivo mediante un Intent explícito; la fotografía temporal se elimina tras el OCR o al cancelar. No se guarda en una galería desde CobroLab. El OCR ML Kit viene incorporado en el APK.
- Solo se procesa la imagen elegida por el usuario y el texto que el usuario pega o comparte. La referencia se escribe al portapapeles al tocar Buscar SMS por referencia y el portapapeles se consulta únicamente al tocar Pegar los datos en primer plano; no se monitoriza ni se consultan los SMS. Se descartan textos compartidos que no se reconocen como un aviso de pago válido. No se guarda ningún historial de pagos ni el texto de un SMS; las preferencias locales guardan solamente el banco receptor; los valores de remitentes de versiones anteriores se eliminan al actualizar.
- No hay servidor ni envío automático. El formato de un SMS puede ser suplantado, y los formatos cambian. Confirmar los movimientos en el banco antes de entregar un producto o servicio.
- La automatización de SMS requiere revisión de las políticas de la distribución oficial y autorización; no se intenta eludir la protección del dispositivo.

## Compilación
GitHub Actions ejecuta Java 17, Gradle 8.9, Android SDK 35, pruebas unitarias, compilación debug y verificación de firma, permisos y componentes. Para compilar localmente: `gradle :app:testDebugUnitTest :app:assembleDebug`.
