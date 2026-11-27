package com.saizpardo.verja

import com.hivemq.client.mqtt.MqttClient
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient
import com.hivemq.client.mqtt.lifecycle.MqttClientDisconnectedContext
import java.util.UUID
import java.util.concurrent.TimeUnit

class MiMqtt(
    private val onPuertaAbierta: () -> Unit,
    private val onErrorComando: (msg:String) -> Unit
) {
    private lateinit var client: Mqtt5AsyncClient

    private val mqttUser = "zAlVCmj4ZTHaTxkuqpPqcJPl4Oc7Hy7J6UQlxahtwnyBOxZg5L0w31nXbpo1rBC2"
    private val topicAbrir = "verja/abrir"
    private val topicAbierta = "verja/abierta"

    init {
        setupMqttClient{}
    }

    fun reconectaMqtt() {
        if ( !client.state.isConnected ) {
            setupMqttClient{}
        }
    }

    private fun setupMqttClient( despues: () -> Unit) {
        // Configuraciones globales de reconexión y keep-alive en el builder
        client = MqttClient.builder()
            .useMqttVersion5()
            .serverHost("mqtt.flespi.io")
            .serverPort(1883)
            .identifier("AndroidApp_${UUID.randomUUID().toString().substring(0, 8)}")
            // Escuchador para re-suscribirnos automáticamente cada vez que se recupere la conexión
            .addDisconnectedListener { context: MqttClientDisconnectedContext ->
                println("Desconectado de MQTT. La librería reintentará reconectar automáticamente...")
            }
            .buildAsync()

        // Primera conexión manual
        connectAndSubscribe(despues = despues )
    }

    private fun connectAndSubscribe( despues: () -> Unit ) {
        client.connectWith()
            .keepAlive(60)
            .simpleAuth()
            .username(mqttUser)
            .password(ByteArray(0))
            .applySimpleAuth()
            .send()
            .whenComplete { _, throwable ->
                if (throwable == null) {
                    println("Conectado a flespi MQTT exitosamente")
                    subscribeToTopic()
                    despues()
                } else {
                    println("Fallo la conexión MQTT inicial: ${throwable.message}")
                }
            }
    }

    private fun subscribeToTopic() {
        client.subscribeWith()
            .topicFilter(topicAbierta)
            .callback { publish ->
                val payload = String(publish.payloadAsBytes)
                println("Mensaje recibido en $topicAbierta: $payload")
                onPuertaAbierta()
            }
            .send()
            .whenComplete { _, throwable ->
                if (throwable == null) {
                    println("Suscrito correctamente a $topicAbierta")
                } else {
                    println("Error al suscribirse: ${throwable.message}")
                }
            }
    }

    fun publishOpenCommand() {
        if (!client.state.isConnected) {
            setupMqttClient{ publishOpenCommandPlain() }
        } else {
            publishOpenCommandPlain()
        }
    }

    private fun publishOpenCommandPlain() {
        if (client.state.isConnected) {
            client.publishWith()
                .topic(topicAbrir)
                .payload("abrir".toByteArray())
                .send()
                .whenComplete { _, throwable ->
                    if (throwable != null) {
                        println("Error al publicar comando: ${throwable.message}")
                        onErrorComando("Error al publicar")
                    } else {
                        println("Comando de apertura enviado")
                    }
                }
        } else {
            println("Cliente desconectado al intentar abrir.")
            onErrorComando("Cliente no conectado")
        }
    }

    fun disconnect() {
        if (client.state.isConnected) {
            client.disconnect()
        }
    }
}