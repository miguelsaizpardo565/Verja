package com.saizpardo.verja

import android.util.Log
import okhttp3.*
import java.io.IOException

class Post : OkHttpClient() {
    val requestBody = FormBody.Builder()
        .add("pwd", "s4Turno***")
        .add("set", "1")
        .build()

    val request = Request.Builder()
        .url("http://varios.mywebcommunity.org/verja.php")
        .post(requestBody)
        .build()

    fun doPost() {
        newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // Manejar error de red
                Log.e("POST", "Fallo: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                // Procesar respuesta
                val responseBody = response.body?.string()
                Log.d("POST", "Respuesta: $responseBody")
            }
        })

    }

}