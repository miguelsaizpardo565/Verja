#include <ESP8266WiFi.h>
#include <PubSubClient.h>

// --- CONFIGURACIÓN DE RED ---
const char* ssid = "casa";
const char* password = "lavidaessueno";

// Configuración de IP Fija
IPAddress local_IP(192, 168, 1, 251);     
IPAddress gateway(192, 168, 1, 1);         
IPAddress subnet(255, 255, 255, 0);        
IPAddress primaryDNS(8, 8, 8, 8);          

// --- CONFIGURACIÓN MQTT (FLESPI) ---
const char* mqtt_server = "mqtt.flespi.io";
const int mqtt_port = 1883;
const char* mqtt_user = "zAlVCmj4ZTHaTxkuqpPqcJPl4Oc7Hy7J6UQlxahtwnyBOxZg5L0w31nXbpo1rBC2"; 
const char* mqtt_pass = ""; 

// Tópicos
const char* topic_sub_abrir = "verja/abrir";
const char* topic_pub_abierta = "verja/abierta";
const char* topic_pub_llamada = "portero/llamada";

// Pines
const int RELAY_PIN = 0;     // GPIO0 para el relé (Nota: cuidado con los pines del ESP-01 al arrancar, GPIO0 debe estar en HIGH en boot)
const int PORTERO_PIN = 2;   // GPIO2 para la señal del portero

WiFiClient espClient;
PubSubClient client(espClient);

// Variables para control no bloqueante del relé (1 segundo)
unsigned long relayStartTime = 0;
bool relayActive = false;
const unsigned long relayDuration = 1000; 

// Variables para antirrebote y flanco del GPIO2
int lastPorteroState = HIGH;
int currentPorteroState = HIGH;
unsigned long lastDebounceTime = 0;
const unsigned long debounceDelay = 50; // 50 ms de debounce

void check_setup_wifi() {
  if ( WiFi.status() != WL_CONNECTED ) {
    delay(10);
    Serial.println();
    Serial.print("Conectando a ");
    Serial.println(ssid);

    if (!WiFi.config(local_IP, gateway, subnet, primaryDNS)) {
      Serial.println("¡Falló la configuración de la IP estática!");
    }

    WiFi.begin(ssid, password);

    while (WiFi.status() != WL_CONNECTED) {
      delay(500);
      Serial.print(".");
    }

    Serial.println("");
    Serial.println("WiFi conectado");
    Serial.print("Dirección IP: ");
    Serial.println(WiFi.localIP());
  }
}

void callback(char* topic, byte* payload, unsigned int length) {
  Serial.print("Mensaje recibido en [");
  Serial.print(topic);
  Serial.print("] ");
  
  String message = "";
  for (unsigned int i = 0; i < length; i++) {
    message += (char)payload[i];
  }
  Serial.println(message);

  // Si recibimos un mensaje en "verja/abrir"
  if (String(topic) == topic_sub_abrir) {
    digitalWrite(RELAY_PIN, LOW); // Activar relé (ajustar si tu módulo invierte la lógica)
    relayStartTime = millis();
    relayActive = true;
    Serial.println("Relé activado.");
  }
}

void reconnect() {
  while (!client.connected()) {
    Serial.print("Intentando conexión MQTT...");
    String clientId = "ESP8266Client-Verja";
    clientId += String(ESP.getChipId());
    
    if (client.connect(clientId.c_str(), mqtt_user, mqtt_pass)) {
      Serial.println("conectado");
      client.subscribe(topic_sub_abrir);
    } else {
      Serial.print("falló, rc=");
      Serial.print(client.state());
      Serial.println(" intentando de nuevo en 5 segundos");
      delay(5000);
    }
  }
}

void setup() {
  pinMode(RELAY_PIN, OUTPUT);
  digitalWrite(RELAY_PIN, HIGH); // Estado inicial apagado

  // Configurar GPIO2 con resistencia de pull-up interna
  pinMode(PORTERO_PIN, INPUT_PULLUP);
  lastPorteroState = digitalRead(PORTERO_PIN);
  currentPorteroState = lastPorteroState;

  Serial.begin(115200);
  check_setup_wifi();
  
  client.setServer(mqtt_server, mqtt_port);
  client.setCallback(callback);
}

void loop() {
  check_setup_wifi();

  if (!client.connected()) {
    reconnect();
  }
  client.loop();

  // --- 1. GESTIÓN DEL RELÉ (Temporizador no bloqueante) ---
  if (relayActive && (millis() - relayStartTime >= relayDuration)) {
    digitalWrite(RELAY_PIN, HIGH); // Apagar relé
    relayActive = false;
    Serial.println("Relé desactivado.");

    if (client.publish(topic_pub_abierta, "abierta")) {
      Serial.println("Mensaje publicado: verja/abierta");
    } else {
      Serial.println("Error al publicar en flespi (verja/abierta)");
    }
  }

  // --- 2. LECTURA Y DETECCIÓN DEL PORTERO (GPIO2 -> LOW) ---
  int reading = digitalRead(PORTERO_PIN);

  // Si el estado cambió (por ruido o pulsación real)
  if (reading != lastPorteroState) {
    lastDebounceTime = millis();
  }

  // Si ha pasado el tiempo de debounce, aceptamos el cambio como válido
  if ((millis() - lastDebounceTime) > debounceDelay) {
    if (reading != currentPorteroState) {
      currentPorteroState = reading;

      // Si el estado estable es LOW (flanco de bajada)
      if (currentPorteroState == LOW) {
        Serial.println("¡Llamada de portero detectada (GPIO2 LOW)!");
        if (client.connected()) {
          if (client.publish(topic_pub_llamada, "llamada")) {
            Serial.println("Mensaje publicado: portero/llamada");
          } else {
            Serial.println("Error al publicar en flespi (portero/llamada)");
          }
        }
      }
    }
  }
  lastPorteroState = reading;
}