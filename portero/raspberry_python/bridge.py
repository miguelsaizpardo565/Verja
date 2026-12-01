import json
import logging
import os
from firebase_admin import credentials, initialize_app, messaging
import paho.mqtt.client as mqtt

# Configurar logs
logging.basicConfig(
    level=logging.INFO, format="%(asctime)s - %(levelname)s - %(message)s"
)

# --- CONFIGURACIÓN DE FLESPI ---
FLESPI_TOKEN = os.getenv("FLESPI_TOKEN", "zAlVCmj4ZTHaTxkuqpPqcJPl4Oc7Hy7J6UQlxahtwnyBOxZg5L0w31nXbpo1rBC2")
MQTT_BROKER = "mqtt.flespi.io"
MQTT_PORT = 1883
MQTT_TOPIC = "portero/llamada"

# --- CONFIGURACIÓN DE FIREBASE ---
FIREBASE_CREDENTIALS_PATH = os.path.join(
    os.path.dirname(__file__), "serviceAccountKey.json"
)

# Inicializar Firebase Admin SDK
cred = credentials.Certificate(FIREBASE_CREDENTIALS_PATH)
initialize_app(cred)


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

    # Construir el mensaje para Firebase Cloud Messaging (FCM)
    fcm_message = messaging.Message(
        data={
            "title": "¡Llamada en el Portero!",
            "body": "Alguien está llamando a la puerta.",
            "caller": "Portero",
            "click_action": "FLAT_NOTIFICATION_CLICK",
            "type": "portero_call",
            "payload": payload_str,
        },
        topic="portero_llamada",  # Asegúrate de suscribir el dispositivo a este topic
        android=messaging.AndroidConfig(
            priority="high",
        )
    )

    # Enviar la notificación a través de Firebase
    response = messaging.send(fcm_message)
    logging.info(f"Notificación FCM enviada correctamente: {response}")

  except Exception as e:
    logging.error(f"Error procesando mensaje o enviando FCM: {e}")


def main():
  client = mqtt.Client()
  client.username_pw_set(username=FLESPI_TOKEN, password="")

  client.on_connect = on_connect
  client.on_message = on_message

  logging.info(f"Conectando a {MQTT_BROKER}:{MQTT_PORT}...")
  client.connect(MQTT_BROKER, MQTT_PORT, 60)

  client.loop_forever()


if __name__ == "__main__":
  main()
