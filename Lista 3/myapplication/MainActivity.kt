package com.example.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.myapplication.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.sp
//-----------------------------------------------------------------STATUSY
enum class Status {
    OCZEKUJE,
    POBIERANIE,
    ZAKONCZONO,
    ANULOWANO
}

//----------------------------------
data class Zdarzenie(
    val id: Int,
    val tresc: String
)

//---------------------------------------------------------------------KLASY DANYCH
class Repozytorium{
    data class Plik(
        val id: Int,
        val nazwa: String,
        val rozmiar: Int,
        val postep: Int = 0,
        val status: Status = Status.OCZEKUJE
    )

    val pliki = listOf(
        Plik(1, "Lista3.pdf", 20),
        Plik(2, "Mała Syrenka.mp4", 900),
        Plik(3, "Kot.jpg", 200),
        Plik(4, "Czerwone Korale.mp3", 70)
    )

    fun download(fileId: Int): Flow<Int> = flow {
        emit(0)

        for (postep in 25..100 step 25) {
            delay(1000)
            emit(postep)
        }
    }
}

//---------------------------------------------------------------------VIEWMODEL
class MonitorPobierania(private val repozytorium: Repozytorium) : ViewModel() {

    private var licznikZdarzen = 0

    private val _zdarzenia = MutableSharedFlow<Zdarzenie>(
        replay = 0,
        extraBufferCapacity = 0
    )
    val zdarzenia: SharedFlow<Zdarzenie> = _zdarzenia.asSharedFlow()
    val liczbaOdbiorcow: StateFlow<Int> = _zdarzenia.subscriptionCount
    private val _pliki = MutableStateFlow(repozytorium.pliki)
    val pliki: StateFlow<List<Repozytorium.Plik>> = _pliki.asStateFlow()

    private var zadaniePobierania: Job? = null

    fun pobierzPlik(idPliku: Int) {

        if (zadaniePobierania?.isCompleted == false) {
            return
        }

        zadaniePobierania = viewModelScope.launch {

            wyslijPowiadomienie("Rozpoczęto pobieranie")

            repozytorium.download(idPliku).collect { postep ->

                _pliki.value = _pliki.value.map { plik ->

                    if (plik.id == idPliku) {
                        plik.copy(
                            postep = postep,
                            status = if (postep == 100)
                                Status.ZAKONCZONO
                            else
                                Status.POBIERANIE
                        )
                    } else {
                        plik
                    }
                }
            }

            wyslijPowiadomienie("Zakończono pobieranie")
        }

    }
    fun testPowiadomienia() {
        wyslijPowiadomienie("Test powiadomienia")
    }

    private fun wyslijPowiadomienie(tresc: String) {
        viewModelScope.launch {
            licznikZdarzen++

            _zdarzenia.emit(
                Zdarzenie(licznikZdarzen, tresc)
            )
        }
    }

    fun anulujPobieranie() {

        if (_pliki.value.none { it.status == Status.POBIERANIE }) {
            return
        }

        zadaniePobierania?.cancel()

        _pliki.value = _pliki.value.map { plik ->
            if (plik.status == Status.POBIERANIE) {
                plik.copy(status = Status.ANULOWANO)
            } else {
                plik
            }
            }

        wyslijPowiadomienie("Anulowano pobieranie")
    }
}

//-------------------------------------------------------------------------------------------------------------------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {

            val monitor: MonitorPobierania = viewModel {
                MonitorPobierania(Repozytorium())
            }

            val pliki by monitor.pliki.collectAsStateWithLifecycle()
            val liczbaOdbiorcow by monitor.liczbaOdbiorcow.collectAsStateWithLifecycle()

            MyApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->

                    EkranPobierania(
                        pliki = pliki,
                        zdarzenia = monitor.zdarzenia,
                        liczbaOdbiorcow = liczbaOdbiorcow,
                        pobierz = { idPliku ->
                            monitor.pobierzPlik(idPliku)
                        },
                        anuluj = {
                            monitor.anulujPobieranie()
                        },
                        test = {
                            monitor.testPowiadomienia()
                        },
                        modifier = Modifier.padding(innerPadding)
                    )

                }
            }
        }
    }
}

//---------------------------------------------------------------------EKRAN
@Composable
fun EkranPobierania(
    pliki: List<Repozytorium.Plik>,
    zdarzenia: SharedFlow<Zdarzenie>,
    liczbaOdbiorcow: Int,
    pobierz: (Int) -> Unit,
    anuluj: () -> Unit,
    test: () -> Unit,
    modifier: Modifier = Modifier
) {
    val czyTrwaPobieranie = pliki.any {
        it.status == Status.POBIERANIE
    }

    Column(
        modifier = modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("Pliki", fontSize = 26.sp)

        Spacer(modifier = Modifier.height(20.dp))

        for (plik in pliki) {

            Text(text = plik.nazwa)

            Text(text = "Rozmiar: ${plik.rozmiar} MB")

            Text(text = "Postęp: ${plik.postep}%")

            LinearProgressIndicator(
                progress = { plik.postep / 100f },
                modifier = Modifier.fillMaxWidth()
            )

            Text(text = "Status: ${plik.status}")

            Row {
                Button(
                    onClick = { pobierz(plik.id) },
                    enabled = !czyTrwaPobieranie
                ) {
                    Text(
                        if (plik.status == Status.OCZEKUJE)
                            "Pobierz"
                        else
                            "Pobierz ponownie"
                    )
                }

                Button(
                    onClick = { anuluj() },
                    enabled = plik.status == Status.POBIERANIE
                ) {
                    Text("Anuluj")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        HorizontalDivider()

        Spacer(modifier = Modifier.height(20.dp))

        Text("Odbiorcy", fontSize = 26.sp)

        Text("Liczba aktywnych odbiorców: $liczbaOdbiorcow")

        Spacer(modifier = Modifier.height(20.dp))

        Row(modifier = Modifier.fillMaxWidth()) {

            Column(modifier = Modifier.weight(1f)) {
                PanelOdbiorcy("Odbiorca A", zdarzenia)
            }

            Column(modifier = Modifier.weight(1f)) {
                PanelOdbiorcy("Odbiorca B", zdarzenia)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(onClick = { test() }) {
            Text("Test powiadomienia")
        }
    }
}
//---------------------------------------------------------------------------------
@Composable
fun PanelOdbiorcy(
    nazwa: String,
    zdarzenia: SharedFlow<Zdarzenie>
) {
    var czyDolaczony by rememberSaveable { mutableStateOf(false) }
    var licznik by remember { mutableStateOf(0) }
    var ostatnieId by remember { mutableStateOf(0) }
    var ostatniKomunikat by remember { mutableStateOf("Brak") }
    val wlasciciel = LocalLifecycleOwner.current

    LaunchedEffect(czyDolaczony, zdarzenia, wlasciciel) {
        if (czyDolaczony) {
            wlasciciel.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                zdarzenia.collect { zdarzenie ->
                    licznik++
                    ostatnieId = zdarzenie.id
                    ostatniKomunikat = zdarzenie.tresc
                }
            }
        }
    }

    Column {
        Text(nazwa)

        Button(
            onClick = {
                czyDolaczony = !czyDolaczony
            }
        ) {
            Text(
                if (czyDolaczony)
                    "Opuść"
                else
                    "Dołącz"
            )
        }

        Text("Liczba odebranych zdarzeń: $licznik")
        Text("Ostatni komunikat: $ostatniKomunikat")
    }
}