# CuadraYA 0.23.0 — Validación Android

CuadraYA compara los datos visibles de un capture de Pago Móvil con el texto de un SMS bancario que el comerciante copia o comparte. No tiene conexión bancaria, no procesa pagos y no confirma abonos. Esta distribución privada está destinada a validar el funcionamiento con los bancos de Venezuela antes de publicar la aplicación.

## Uso
1. Instala el APK únicamente si el dispositivo lo permite. Mantén Play Protect activado; si hay una advertencia de seguridad o bloqueo, detén la instalación y avisa al desarrollador.
2. Lee el aviso inicial y pulsa **Entendido, empezar**. Se recuerda la aceptación localmente.
3. En **Banco receptor**, elige el banco donde recibes tus pagos. El código de cuatro dígitos identifica la institución, no es un número de remitente SMS. La selección queda guardada.
4. En **Comprobante del cliente**, toma una fotografía, sube un capture o busca una imagen local de WhatsApp. También puedes compartir una imagen desde WhatsApp o el álbum con CuadraYA. El OCR se ejecuta en el dispositivo y los datos quedan visibles, sin edición. Al fotografiar otra pantalla, toca los números para enfocar y evita los reflejos. La cámara aplica hasta tres lecturas locales de la misma foto: original con orientación y tamaño acotados, contraste y nitidez moderada, y una variante de lectura de pantalla si faltan datos esenciales. No se inventan campos ni se recupera una discrepancia por mayoría; los valores contradictorios siguen sin identificar. El visor ajusta la vista previa al área útil sin deformar la imagen, reduciendo únicamente bandas negras exteriores que reconozca como vacías. La imagen original completa sigue disponible al pulsar Ampliar imagen. El ajuste visual no interviene en el OCR. Pulsa **Continuar (SMS banco)** para avanzar cuando la referencia sea legible.
5. Pulsa **Buscar SMS por referencia**. CuadraYA envía la referencia exacta al buscador de la app de Mensajes predeterminada si admite esa acción. Si no, hay una alternativa manual. Al pulsar Buscar SMS se coloca la nueva referencia en el portapapeles. Se rechazan textos copiados antes de la comparación/búsqueda actual y la referencia aislada; copia el aviso completo después de iniciar la búsqueda. Selecciona únicamente el SMS del pago recibido, cópialo, vuelve a CuadraYA y toca **Pegar mensaje copiado** (o compártelo con CuadraYA).
6. La comparación aparece automáticamente: muestra los seis criterios, los valores de ambas fuentes y el porcentaje, aunque coincidan al 100 %. Si un dato no consta o un teléfono está parcialmente oculto, no se considera coincidencia completa. El banco del pagador es informativo. El botón del visor permite ampliar la imagen y ver la comparación.
7. Confirma los movimientos de tu cuenta desde la banca antes de entregar un producto o servicio. Pulsa **Listo / Nueva comparación** para empezar de nuevo.

## Catálogo
27 instituciones de los catálogos consultados de códigos de pago móvil/interbancario, incluyendo Banco Agrícola de Venezuela e Instituto Municipal de Crédito Popular, cuya disponibilidad de pago móvil debe confirmarse. Se excluye el Banco Central de Venezuela (no es un banco receptor comercial). Los códigos y nombres están en BankEngine.Bank; los alias históricos (Mi Banco/R4, Bicentenario/BDT) están alineados con los nombres actuales.
Fuentes consultadas: https://docs.alibanca.com/bancos y https://linksve.com/herramientas/codigos-de-bancos. El documento BCV enlazado desde LinksVE no pudo abrirse directamente; por tanto el catálogo debe confirmarse durante la validación real.

Formatos SMS: se mantienen los formatos ya observados para Banco de Venezuela, Banesco y Mercantil y el reconocimiento de Bancaribe (pendiente de muestra real). Para los demás bancos, se acepta únicamente texto cuyo encabezado identifica explícitamente el banco seleccionado, manifiesta una recepción de Pago Móvil y contiene monto, referencia, fecha y hora inequívocos. Los formatos no reconocidos no se consideran coincidencias; se deben contrastar con muestras reales anonimizadas. El banco receptor no se inventa a partir de la selección del usuario. La identidad y autenticidad del remitente no se verifican: solo se compara texto aportado voluntariamente.

## Privacidad
- No se solicita acceso a SMS, notificaciones, accesibilidad, contactos, llamadas, Internet ni ubicación. La cámara se abre mediante un Intent explícito; la fotografía temporal se elimina tras el OCR o al cancelar.
- Solo se procesa la imagen elegida y el texto que el usuario pega o comparte; no se consulta la bandeja de Mensajes ni las conversaciones de WhatsApp. Nunca copies códigos de seguridad.
- El OCR es local. No hay servidor, historial de pagos ni envío automático; la referencia se copia al portapapeles únicamente al pulsar una acción de búsqueda. El SMS se lee del portapapeles solo al pulsar Pegar, si su fecha de copia corresponde a la comparación/búsqueda actual.
- Se guardan únicamente el banco receptor y la aceptación del mensaje de bienvenida. El identificador de instalación sigue siendo ve.cobrolab.app.
- Esta versión no tiene pantalla de prueba, simulaciones ni diagnóstico de laboratorio. Las pruebas automatizadas se conservan únicamente en el código de desarrollo.

## Compilación
GitHub Actions ejecuta Java 17, Gradle 8.9, Android SDK 35, pruebas unitarias, compilación APK y verificación de firma, permisos y componentes.
