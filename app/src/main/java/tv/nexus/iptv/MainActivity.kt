package tv.nexus.iptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val NexusBackground = Color(0xFF0A0D10)
private val NexusSurface = Color(0xFF121820)
private val NexusCyan = Color(0xFF00D2FF)
private val NexusMint = Color(0xFF35E5D7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = NexusCyan,
                    secondary = NexusMint,
                    background = NexusBackground,
                    surface = NexusSurface,
                    onPrimary = NexusBackground,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                NexusHomeScreen()
            }
        }
    }
}

@Composable
private fun NexusHomeScreen() {
    val sections = listOf("Início", "TV", "Filmes", "Séries", "Definições")
    var selectedSection by rememberSaveable { mutableStateOf("Início") }

    Surface(modifier = Modifier.fillMaxSize(), color = NexusBackground) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp, vertical = 30.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NEXUS",
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 3.sp
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "IPTV",
                    color = NexusCyan,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                sections.forEach { section ->
                    Button(
                        onClick = { selectedSection = section },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedSection == section) NexusCyan else NexusSurface,
                            contentColor = if (selectedSection == section) NexusBackground else Color.LightGray
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(start = 7.dp)
                    ) {
                        Text(section, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(42.dp))

            Text(
                text = when (selectedSection) {
                    "TV" -> "Televisão em direto"
                    "Filmes" -> "Biblioteca de filmes"
                    "Séries" -> "As tuas séries"
                    "Definições" -> "Configuração da aplicação"
                    else -> "O teu entretenimento, num só lugar."
                },
                color = Color.White,
                fontSize = 31.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = when (selectedSection) {
                    "TV" -> "Categorias, canais e guia de programação."
                    "Filmes" -> "Filmes do teu serviço IPTV, enriquecidos com informação TMDB."
                    "Séries" -> "Séries, temporadas e episódios."
                    "Definições" -> "Liga a tua conta Xtream Codes para começar."
                    else -> "Liga uma conta Xtream Codes para carregar canais, filmes, séries e EPG."
                },
                color = Color(0xFF9BA8B5),
                fontSize = 16.sp
            )

            Spacer(Modifier.height(34.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                HomeTile(
                    title = "TV EM DIRETO",
                    subtitle = "Canais e EPG",
                    modifier = Modifier.weight(1f)
                )
                HomeTile(
                    title = "FILMES",
                    subtitle = "Biblioteca VOD",
                    modifier = Modifier.weight(1f)
                )
                HomeTile(
                    title = "SÉRIES",
                    subtitle = "Temporadas e episódios",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HomeTile(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(150.dp)
            .background(NexusSurface, RoundedCornerShape(16.dp))
            .padding(20.dp),
        contentAlignment = Alignment.BottomStart
    ) {
        Column {
            Text(title, color = NexusCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(subtitle, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
