from datetime import datetime
import json
import logging
import os
import subprocess
import threading
import time
from firebase_admin import credentials, initialize_app, messaging
import paho.mqtt.client as mqtt

# Configurar logs
logging.basicConfig(
    level=logging.INFO, format="%(asctime)s - %(levelname)s - %(message)s"
)

# --- CONFIGURACIÓN DE FLESPI ---
FLESPI_TOKEN = os.getenv(
    "FLESPI_TOKEN",
    "zAlVCmj4ZTHaTxkuqpPqcJPl4Oc7Hy7J6UQlxahtwnyBOxZg5L0w31nXbpo1rBC2",
)
MQTT_BROKER = "mqtt.flespi.io"
MQTT_PORT = 1883
MQTT_TOPIC = "portero/llamada"

# --- CONFIGURACIÓN DE FIREBASE ---
FIREBASE_CREDENTIALS_PATH = os.path.join(
    os.path.dirname(__file__), "serviceAccountKey.json"
)

# --- CONFIGURACIÓN DE GRABACIÓN (FFMPEG) Y GOOGLE DRIVE (RCLONE) ---
RTSP_URL = os.getenv(
    "RTSP_URL", "rtsp://cantueso:Pilonte129@192.168.1.26:554/stream1"
)
DURACION_VIDEO_SEG = int(os.getenv("DURACION_VIDEO_SEG", "15"))
DIR_VIDEOS_LOCAL = os.getenv("DIR_VIDEOS_LOCAL", "/tmp/videos_portero")
BORRAR_LOCAL_TRAS_SUBIR = True

RCLONE_REMOTE = "gdrive"
RCLONE_DEST_DIR = "videos-portero-cantueso"
RCLONE_CONTIMEOUT = "15s"
RCLONE_TIMEOUT = "30s"
# Si el servicio systemd corre con otro usuario, indica aquí la ruta explícita a rclone.conf si hace falta
RCLONE_CONFIG_PATH = os.getenv("RCLONE_CONFIG_PATH", "")

# Evita solapar dos grabaciones si llegan llamadas muy seguidas
grabacion_lock = threading.Lock()

# Inicializar Firebase Admin SDK
cred = credentials.Certificate(FIREBASE_CREDENTIALS_PATH)
initialize_app(cred)


def enviar_notificacion_fcm(payload_str: str, nombre_archivo: str = "") -> None:
  data_fcm = {
      "title": "¡Llamada en el Portero!",
      "body": "Alguien está llamando a la puerta.",
      "caller": "Portero",
      "click_action": "FLAT_NOTIFICATION_CLICK",
      "type": "portero_call",
      "payload": payload_str,
  }
  if nombre_archivo:
    data_fcm["video_file"] = nombre_archivo
    data_fcm["drive_folder"] = RCLONE_DEST_DIR

  fcm_message = messaging.Message(
      data=data_fcm,
      topic="portero_llamada",
      android=messaging.AndroidConfig(
          priority="high",
      ),
  )
  response = messaging.send(fcm_message)
  logging.info(f"Notificación FCM enviada correctamente: {response}")


def grabar_video_rtsp(ruta_local: str) -> bool:
  os.makedirs(os.path.dirname(ruta_local), exist_ok=True)
  cmd_ffmpeg = [
      "ffmpeg",
      "-y",
      "-rtsp_transport",
      "tcp",
      "-i",
      RTSP_URL,
      "-t",
      str(DURACION_VIDEO_SEG),
      "-c:v",
      "copy",
      "-c:a",
      "aac",
      "-movflags",
      "+faststart",
      ruta_local,
  ]
  try:
    logging.info(f"Iniciando grabación ({DURACION_VIDEO_SEG}s): {ruta_local}")
    subprocess.run(
        cmd_ffmpeg,
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.PIPE,
        timeout=DURACION_VIDEO_SEG + 25,
    )
    logging.info(f"Grabación completada: {ruta_local}")
    return True
  except subprocess.TimeoutExpired:
    logging.error(f"Timeout grabando vídeo con ffmpeg: {ruta_local}")
  except subprocess.CalledProcessError as e:
    err_msg = e.stderr.decode("utf-8", errors="ignore").strip() if e.stderr else ""
    logging.error(f"Error de ffmpeg ({e.returncode}): {err_msg}")
  except Exception as e:
    logging.error(f"Error inesperado grabando vídeo: {e}")
  return False


def subir_a_google_drive(ruta_local: str) -> bool:
  destino = f"{RCLONE_REMOTE}:{RCLONE_DEST_DIR}"
  cmd_upload = [
      "rclone",
      "copy",
      ruta_local,
      destino,
      "--contimeout",
      RCLONE_CONTIMEOUT,
      "--timeout",
      RCLONE_TIMEOUT,
  ]
  if RCLONE_CONFIG_PATH:
    cmd_upload.extend(["--config", RCLONE_CONFIG_PATH])

  try:
    logging.info(f"Subiendo {ruta_local} a {destino}...")
    subprocess.run(
        cmd_upload,
        check=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        timeout=60,
    )
    logging.info(f"Subida a Google Drive completada: {ruta_local}")
    return True
  except subprocess.TimeoutExpired:
    logging.error(f"Timeout subiendo a Google Drive: {ruta_local}")
  except subprocess.CalledProcessError as e:
    err_msg = e.stderr.decode("utf-8", errors="ignore").strip() if e.stderr else ""
    logging.error(f"Error de rclone ({e.returncode}): {err_msg}")
  except Exception as e:
    logging.error(f"Error inesperado subiendo a Google Drive: {e}")
  return False


def procesar_llamada_y_grabar(payload_str: str) -> None:
  if not grabacion_lock.acquire(blocking=False):
    logging.warning(
        "Ya hay una grabación/subida en curso; se omite disparo duplicado."
    )
    return

  try:
    timestamp = datetime.now().strftime("%Y-%m-%d_%H-%M-%S")
    nombre_archivo = f"portero_{timestamp}.mp4"
    ruta_local = os.path.join(DIR_VIDEOS_LOCAL, nombre_archivo)

    # 1. Enviar notificación FCM de inmediato para no retrasar el aviso al móvil
    try:
      enviar_notificacion_fcm(payload_str, nombre_archivo)
    except Exception as e:
      logging.error(f"Error enviando FCM: {e}")

    # 2. Grabar clip de vídeo desde el flujo RTSP y subirlo a Google Drive
    if grabar_video_rtsp(ruta_local):
      subido = subir_a_google_drive(ruta_local)
      if subido and BORRAR_LOCAL_TRAS_SUBIR and os.path.exists(ruta_local):
        os.remove(ruta_local)
        logging.info(f"Archivo local eliminado tras subida: {ruta_local}")
  finally:
    grabacion_lock.release()


# Callbacks de MQTT
def on_connect(client, userdata, flags, rc):
  if rc == 0:
    logging.info("Conectado exitosamente al broker MQTT de flespi")
    client.subscribe(MQTT_TOPIC)
    logging.info(f"Suscrito al tópico: {MQTT_TOPIC}")
  else:
    logging.error(f"Error de conexión a MQTT, código de retorno: {rc}")


def on_message(client, userdata, msg):
  try:
    payload_str = msg.payload.decode("utf-8")
    logging.info(f"Mensaje recibido en {msg.topic}: {payload_str}")

    hilo = threading.Thread(
        target=procesar_llamada_y_grabar,
        args=(payload_str,),
        daemon=True,
    )
    hilo.start()

  except Exception as e:
    logging.error(f"Error procesando mensaje MQTT: {e}")


def main():
  client = mqtt.Client()
  client.username_pw_set(username=FLESPI_TOKEN, password="")

  client.on_connect = on_connect
  client.on_message = on_message

  while True:
    try:
      logging.info(f"Conectando a {MQTT_BROKER}:{MQTT_PORT}...")
      client.connect(MQTT_BROKER, MQTT_PORT, 60)
      client.loop_forever()
    except Exception as e:
      logging.error(f"Error en conexión o bucle MQTT: {e}. Reintentando en 5s...")
      time.sleep(5)


if __name__ == "__main__":
  main()