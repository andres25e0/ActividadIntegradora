// Intermediario de TuStudio para la API Responses de OpenAI (Google Apps Script).
// La app solo envía el texto; aquí se agregan el modelo, las instrucciones y la clave secreta.
// La clave se guarda en Configuración del proyecto > Propiedades del script con el nombre OPENAI_API_KEY.
// Implementación: aplicación web, ejecutar como yo, acceso para cualquier persona.
var MODELO = 'gpt-6-luna';
var INSTRUCCIONES = 'Eres el asistente escolar de TuStudio. Responde en español, con claridad y extensión moderada, como máximo 350 palabras. Usa texto sencillo.';
var MAX_CARACTERES = 13000;
var LIMITE_DIARIO = 200;

function doPost(e) {
  try {
    var datos = leerJson(e && e.postData ? e.postData.contents : '');
    var texto = String(datos.input || '').trim();
    if (!texto || texto.length > MAX_CARACTERES) return responderError(400, 'invalid_input', 'El texto está vacío o es demasiado largo.');
    var clave = PropertiesService.getScriptProperties().getProperty('OPENAI_API_KEY');
    if (!clave) return responderError(500, 'missing_key', 'Falta configurar OPENAI_API_KEY en el intermediario.');
    if (!registrarUso()) return responderError(429, 'daily_limit', 'Se alcanzó el límite diario de consultas.');
    var solicitud = { model: MODELO, instructions: INSTRUCCIONES, input: texto, reasoning: { effort: 'none' }, max_output_tokens: 1200, store: false };
    var opciones = { method: 'post', contentType: 'application/json', headers: { Authorization: 'Bearer ' + clave }, payload: JSON.stringify(solicitud), muteHttpExceptions: true };
    var respuesta = UrlFetchApp.fetch('https://api.openai.com/v1/responses', opciones);
    var cuerpo = leerJson(respuesta.getContentText());
    // No se reenvía el mensaje original de OpenAI para no exponer detalles de la cuenta.
    if (cuerpo.error) cuerpo.error = { code: cuerpo.error.code, type: cuerpo.error.type };
    cuerpo.http = respuesta.getResponseCode();
    return salida(cuerpo);
  } catch (error) {
    return responderError(500, 'proxy_error', 'Error interno del intermediario.');
  }
}

// Permite comprobar que la implementación responde sin consumir saldo de OpenAI.
function doGet() {
  return salida({ ok: true, servicio: 'TuStudio' });
}

function leerJson(texto) {
  try {
    return JSON.parse(texto || '{}') || {};
  } catch (error) {
    return {};
  }
}

function responderError(http, codigo, mensaje) {
  return salida({ http: http, error: { code: codigo, message: mensaje } });
}

function salida(objeto) {
  return ContentService.createTextOutput(JSON.stringify(objeto)).setMimeType(ContentService.MimeType.JSON);
}

// Límite global de consultas por día para proteger el saldo de OpenAI.
function registrarUso() {
  var bloqueo = LockService.getScriptLock();
  bloqueo.waitLock(10000);
  try {
    var propiedades = PropertiesService.getScriptProperties();
    var hoy = Utilities.formatDate(new Date(), 'GMT', 'yyyy-MM-dd');
    var partes = (propiedades.getProperty('USO_DIARIO') || '').split('|');
    var usados = partes[0] === hoy ? Number(partes[1] || 0) : 0;
    if (usados >= LIMITE_DIARIO) return false;
    propiedades.setProperty('USO_DIARIO', hoy + '|' + (usados + 1));
    return true;
  } finally {
    bloqueo.releaseLock();
  }
}
