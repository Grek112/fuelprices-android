package com.example.degvielascenas

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

@Composable
fun LocationTestScreen() {

    val context = LocalContext.current

    val fusedLocationClient = remember {
        LocationServices.getFusedLocationProviderClient(context)
    }

    var latitude by remember {
        mutableStateOf<String?>(null)
    }

    var longitude by remember {
        mutableStateOf<String?>(null)
    }

    var accuracy by remember {
        mutableStateOf<String?>(null)
    }

    var status by remember {
        mutableStateOf("Atrašanās vieta vēl nav noteikta.")
    }

    fun getCurrentLocation() {

        val fineGranted =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!fineGranted && !coarseGranted) {
            status = "Nav piešķirta atrašanās vietas atļauja."
            return
        }

        status = "Notiek atrašanās vietas noteikšana..."

        val cancellationTokenSource = CancellationTokenSource()

        fusedLocationClient
            .getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellationTokenSource.token
            )
            .addOnSuccessListener { location ->

                if (location != null) {

                    latitude = location.latitude.toString()
                    longitude = location.longitude.toString()
                    accuracy = location.accuracy.toString()

                    status = "Atrašanās vieta noteikta."

                } else {

                    status = "Neizdevās noteikt atrašanās vietu."
                }
            }
            .addOnFailureListener { exception ->

                status = "Kļūda: ${exception.message}"
            }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->

            val granted =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (granted) {
                getCurrentLocation()
            } else {
                status = "Atrašanās vietas atļauja nav piešķirta."
            }
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {

        Text(
            text = "GPS tests",
            style = MaterialTheme.typography.headlineMedium
        )

        Spacer(
            modifier = Modifier.height(24.dp)
        )

        Button(
            onClick = {

                val permissionGranted =
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED

                if (permissionGranted) {

                    getCurrentLocation()

                } else {

                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        ) {

            Text("Noteikt atrašanās vietu")
        }

        Spacer(
            modifier = Modifier.height(24.dp)
        )

        Text(status)

        Spacer(
            modifier = Modifier.height(20.dp)
        )

        Text(
            text = "Latitude: ${latitude ?: "-"}"
        )

        Text(
            text = "Longitude: ${longitude ?: "-"}"
        )

        Text(
            text = "Accuracy: ${accuracy ?: "-"} m"
        )
    }
}