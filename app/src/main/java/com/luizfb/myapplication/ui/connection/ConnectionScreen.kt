package com.luizfb.myapplication.ui.connection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.ui.theme.MyApplicationTheme

@Composable
fun ConnectionScreen(viewModel: ConnectionViewModel) {
    val serverUrl by viewModel.serverUrl.collectAsState()
    val status by viewModel.status.collectAsState()

    ConnectionScreenContent(
        serverUrl = serverUrl,
        status = status,
        onServerUrlChange = viewModel::onServerUrlChange,
        onTestConnection = viewModel::testConnection
    )
}

@Composable
private fun ConnectionScreenContent(
    serverUrl: String,
    status: ConnectionStatus,
    onServerUrlChange: (String) -> Unit,
    onTestConnection: () -> Unit
) {
    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "MURUS",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Conecte-se ao seu servidor doméstico através da rede Tailscale.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
            )

            OutlinedTextField(
                value = serverUrl,
                onValueChange = onServerUrlChange,
                label = { Text("Endereço do servidor") },
                placeholder = { Text("http://100.x.x.x:3000") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Uri
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Use o IP Tailscale do servidor (ex.: 100.64.x.x) e a porta " +
                    "configurada na API NestJS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 20.dp)
            )

            Button(
                onClick = onTestConnection,
                enabled = serverUrl.isNotBlank() && status !is ConnectionStatus.Testing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Testar conexão")
            }

            StatusIndicator(status = status, modifier = Modifier.padding(top = 20.dp))
        }
    }
}

@Composable
private fun StatusIndicator(status: ConnectionStatus, modifier: Modifier = Modifier) {
    when (status) {
        is ConnectionStatus.Idle -> Unit

        is ConnectionStatus.Testing -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = "Testando conexão...",
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.bodyMedium
            )
        }

        is ConnectionStatus.Connected -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color(0xFF2E7D32)
            )
            Text(
                text = status.message,
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF2E7D32)
            )
        }

        is ConnectionStatus.Error -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = status.message,
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ConnectionScreenPreview() {
    MyApplicationTheme {
        ConnectionScreenContent(
            serverUrl = "http://100.64.10.5:3000",
            status = ConnectionStatus.Idle,
            onServerUrlChange = {},
            onTestConnection = {}
        )
    }
}
