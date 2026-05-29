package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.widget.Toast
import com.example.service.JarvisBackgroundService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ChatEntity
import com.example.data.model.MemoryEntity
import com.example.data.repository.JarvisRepository
import com.example.ui.theme.*
import com.example.ui.viewmodel.JarvisViewModel
import com.example.ui.viewmodel.TopicVisual
import com.example.ui.viewmodel.VisualType
import coil.compose.AsyncImage
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val RECORD_AUDIO_REQUEST_CODE = 4022
    private val NOTIFICATIONS_REQUEST_CODE = 4023

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Check and pre-request crucial audio permissions for vocal command interpretation
        checkAndRequestPermissions()

        setContent {
            val viewModel: JarvisViewModel = viewModel()
            val jetBlackMode by viewModel.jetBlackMode.collectAsState()

            // Handle background intent trigger when launched from notification bar
            LaunchedEffect(intent) {
                if (intent?.getBooleanExtra("TRIGGER_VOICE", false) == true) {
                    delay(300) // minor buffer for layout load
                    viewModel.startVoiceListening()
                }
            }

            // Central theme system respect true battery OLED black state
            MyApplicationTheme(forceJetBlack = jetBlackMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    JarvisMainAppScreen(viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        try {
            JarvisBackgroundService.isAppInForeground = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            JarvisBackgroundService.isAppInForeground = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun checkAndRequestPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), RECORD_AUDIO_REQUEST_CODE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATIONS_REQUEST_CODE)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisMainAppScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) } // 0 = Console, 1 = Visual Core, 2 = Memory Hub, 3 = Tuning

    // Toast and telemetry message sync
    val toastMessage by viewModel.toastMessage.collectAsState()
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.resetToast()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        bottomBar = {
            NavigationBar(
                containerColor = if (viewModel.jetBlackMode.collectAsState().value) Color.Black else MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .border(1.dp, CyberBorder, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .testTag("primary_navigation")
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Active Console") },
                    label = { Text("Console", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyanGlow,
                        selectedTextColor = CyanGlow,
                        unselectedIconColor = LightGreyText,
                        unselectedTextColor = LightGreyText,
                        indicatorColor = DeepCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("tab_console")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.PlayArrow, contentDescription = "Visual gallery telemetry") },
                    label = { Text("Visuals", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyanGlow,
                        selectedTextColor = CyanGlow,
                        unselectedIconColor = LightGreyText,
                        unselectedTextColor = LightGreyText,
                        indicatorColor = DeepCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("tab_visuals")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Star, contentDescription = "Intelligence database") },
                    label = { Text("Memory Hub", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyanGlow,
                        selectedTextColor = CyanGlow,
                        unselectedIconColor = LightGreyText,
                        unselectedTextColor = LightGreyText,
                        indicatorColor = DeepCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("tab_matrix")
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Vocal settings") },
                    label = { Text("Tuning", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyanGlow,
                        selectedTextColor = CyanGlow,
                        unselectedIconColor = LightGreyText,
                        unselectedTextColor = LightGreyText,
                        indicatorColor = DeepCyan.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.testTag("tab_tuning")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> ConsoleTabScreen(viewModel)
                1 -> VisualCoreTabScreen(viewModel)
                2 -> MemoryMatrixTabScreen(viewModel)
                3 -> SystemTuningTabScreen(viewModel)
            }
        }
    }
}

// ======================== CONSOLE TAB SCREEN ========================
@Composable
fun ConsoleTabScreen(viewModel: JarvisViewModel) {
    val chatList by viewModel.chatHistory.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorStr by viewModel.speechError.collectAsState()
    val lowPowerMode by viewModel.lowPowerMode.collectAsState()
    
    val lazyListState = rememberLazyListState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var textInput by remember { mutableStateOf("") }

    // Scroll chat to end dynamically when conversation updates
    LaunchedEffect(chatList.size, isLoading, isListening) {
        if (chatList.isNotEmpty()) {
            lazyListState.animateScrollToItem(chatList.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // --- TOP SECTION: SCI-FI AVATAR REACTOR ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Animated Reactor Ring Core
            JarvisReactorCore(
                isListening = isListening,
                isLoading = isLoading,
                lowPower = lowPowerMode,
                modifier = Modifier.size(72.dp)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1.0f)) {
                Text(
                    text = "JARVIS CORE 4.5",
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = CyanGlow,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (isListening) "SPEECH TRANSLATOR ENGAGED" else if (isLoading) "PROCESSING SCIENCE ALGORITHM" else "STANDBY ACTIVE",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (isListening) OrangeFlame else if (isLoading) ElectricBlue else LightGreyText,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Quick Mic Trigger Widget on Header
            IconButton(
                onClick = {
                    if (isListening) viewModel.stopVoiceListening() else viewModel.startVoiceListening()
                },
                modifier = Modifier
                    .background(
                        if (isListening) OrangeFlame.copy(alpha = 0.25f) else DeepCyan.copy(alpha = 0.5f),
                        CircleShape
                    )
                    .border(
                        1.dp,
                        if (isListening) OrangeFlame else CyberBorder,
                        CircleShape
                    )
                    .testTag("action_speak_header")
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.Clear else Icons.Default.PlayArrow,
                    contentDescription = "Voice prompt trigger",
                    tint = if (isListening) OrangeFlame else CyanGlow
                )
            }
        }

        Divider(color = CyberBorder, thickness = 1.dp)

        // --- MIDDLE SECTION: DIALOGUE STREAM ---
        Box(
            modifier = Modifier
                .weight(1.0f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            if (chatList.isEmpty()) {
                // Futuristic empty state
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Standby Status Link",
                        tint = DeepCyan,
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Sir, my communication arrays are unmarred. Place a voice directive or state a complex scientific inquiry to begin technical telemetry analysis.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        color = LightGreyText,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Recommended scientific topics chips
                    Text(
                        text = "RECOMMENDED ENQUIRIES",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = CyanGlow,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val suggestions = listOf(
                        "Explain Nuclear Fusion mechanics",
                        "Summarize Maxwell Equations",
                        "Remember that speed of light is 299792458 m/s"
                    )
                    suggestions.forEach { topic ->
                        Card(
                            onClick = {
                                textInput = topic
                                viewModel.submitTextQuery(topic)
                            },
                            colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                            border = BorderStroke(0.5.dp, CyberBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = topic,
                                color = LightGreyText,
                                modifier = Modifier.padding(10.dp),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chatList) { chat ->
                        ChatRowBubble(chat, onSpeakerPressed = { viewModel.speak(chat.message) })
                    }
                    
                    if (isLoading) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                                    border = BorderStroke(1.dp, CyberBorder),
                                    shape = RoundedCornerShape(topStart = 0.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = CyanGlow,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Formulating research metrics, Sir...",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            color = CyanGlow
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- SUB SECTION: SPEECH RECOGNIZER ERROR METRICS ---
        errorStr?.let { err ->
            Text(
                text = "SYSTEM FAULT: $err",
                color = Color.Red,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                textAlign = TextAlign.Center
            )
        }

        // --- BOTTOM SECTION: DATA COMMUNICATOR TYPE/MIC BAR ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Main text communicator
            TextField(
                value = textInput,
                onValueChange = { 
                    textInput = it 
                    viewModel.setUserTyping(it.trim().isNotEmpty())
                },
                modifier = Modifier
                    .weight(1.0f)
                    .border(1.dp, CyberBorder, RoundedCornerShape(24.dp))
                    .onFocusChanged { focusState ->
                        viewModel.setUserTyping(focusState.isFocused || textInput.trim().isNotEmpty())
                    }
                    .testTag("text_query_input"),
                placeholder = {
                    Text(
                        "Command Jarvis...",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = LightGreyText
                    )
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = CyberDarkCard,
                    unfocusedContainerColor = Color.Black.copy(alpha = 0.2f),
                    disabledContainerColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.LightGray,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(onSend = {
                    if (textInput.trim().isNotEmpty()) {
                        viewModel.submitTextQuery(textInput)
                        textInput = ""
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                })
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Text send trigger button
            IconButton(
                onClick = {
                    if (textInput.trim().isNotEmpty()) {
                        viewModel.submitTextQuery(textInput)
                        textInput = ""
                        keyboardController?.hide()
                        focusManager.clearFocus()
                    }
                },
                modifier = Modifier
                    .background(DeepCyan, CircleShape)
                    .testTag("btn_send_query")
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send instruction",
                    tint = CyanGlow
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Primary Mic Listener Tap-To-Talk Button
            IconButton(
                onClick = {
                    if (isListening) viewModel.stopVoiceListening() else viewModel.startVoiceListening()
                },
                modifier = Modifier
                    .background(if (isListening) OrangeFlame else DeepCyan, CircleShape)
                    .testTag("btn_vocal_reconfig")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Voice communication center",
                    tint = if (isListening) Color.Black else CyanGlow
                )
            }
        }
    }
}

// Dialog Bubble Card Row for Chat output
@Composable
fun ChatRowBubble(chat: ChatEntity, onSpeakerPressed: () -> Unit) {
    val isUser = chat.role == "user"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Column(horizontalAlignment = Alignment.Start) {
                Card(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .testTag("chat_bubble_jarvis"),
                    colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                    border = BorderStroke(0.5.dp, CyberBorder),
                    shape = RoundedCornerShape(topStart = 0.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "JARVIS",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = CyanGlow,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Vocalize technical logs",
                                tint = OrangeFlame,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onSpeakerPressed() }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = chat.message,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                            color = Color.White,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier
                    .widthIn(max = 285.dp)
                    .testTag("chat_bubble_user"),
                colors = CardDefaults.cardColors(containerColor = DeepCyan),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 0.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "INVESTIGATOR",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = LightGreyText,
                            fontWeight = FontWeight.Bold
                        )
                        if (chat.isVoice) {
                            Text(
                                "VOICE",
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                color = OrangeFlame,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = chat.message,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                        color = Color.White,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

// Custom paint Canvas Jarvis Reactor Sphere
@Composable
fun JarvisReactorCore(
    isListening: Boolean,
    isLoading: Boolean,
    lowPower: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition()
    
    // Glowing pulsing animations if full-power config is active
    val pulseRatio by if (lowPower) {
        remember { mutableStateOf(1.0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0.9f,
            targetValue = 1.15f,
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            )
        )
    }

    val rotationAngle by if (lowPower) {
        remember { mutableStateOf(0.0f) }
    } else {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(3500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            )
        )
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2.0f
            val baseColor = if (isListening) OrangeFlame else if (isLoading) ElectricBlue else CyanGlow

            // Outer Orbit Arc Ring
            drawCircle(
                color = baseColor.copy(alpha = 0.12f),
                radius = radius * pulseRatio,
                style = Stroke(width = 2.dp.toPx())
            )
            
            // Secondary rotating arc
            drawArc(
                brush = Brush.sweepGradient(listOf(baseColor, baseColor.copy(0.1f), baseColor)),
                startAngle = rotationAngle,
                sweepAngle = 320f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx())
            )

            // Dynamic core particle
            drawCircle(
                color = baseColor,
                radius = radius * 0.25f,
            )
        }
    }
}


// ======================== VISUAL CORE CORE TAB SCREEN ========================
@Composable
fun VisualCoreTabScreen(viewModel: JarvisViewModel) {
    val visuals by viewModel.topicVisuals.collectAsState()
    val currentIndex by viewModel.currentVisualIndex.collectAsState()
    
    if (visuals.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Initiating visual core stream...", color = LightGreyText, fontFamily = FontFamily.Monospace)
        }
        return
    }

    // Safely clamp active index
    val activeIndex = currentIndex.coerceIn(0, visuals.size - 1)
    val activeVisual = visuals[activeIndex]

    var viewMode3D by remember { mutableStateOf(true) }
    var swipeOffsetX by remember { mutableStateOf(0f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Aesthetic Screen Header
        Text(
            "VISUAL DIAGNOSTICS MATRIX",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = CyanGlow,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "REAL-TIME 3D PROJECTION OF DISK TOPICS",
            fontSize = 9.sp,
            color = LightGreyText,
            fontFamily = FontFamily.Monospace
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Swipeable Viewer Card with manual touch swipe gestures
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(visuals.size) {
                    detectDragGestures(
                        onDragEnd = {
                            if (swipeOffsetX < -120f) {
                                // Swipe left: Go to next card
                                val nextIdx = (activeIndex + 1) % visuals.size
                                viewModel.selectVisualIndex(nextIdx)
                            } else if (swipeOffsetX > 120f) {
                                // Swipe right: Go to previous card
                                val prevIdx = if (activeIndex - 1 < 0) visuals.size - 1 else activeIndex - 1
                                viewModel.selectVisualIndex(prevIdx)
                            }
                            swipeOffsetX = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            swipeOffsetX += dragAmount.x
                        }
                    )
                }
        ) {
            AnimatedContent(
                targetState = activeVisual,
                transitionSpec = {
                    if (swipeOffsetX < 0) {
                        (slideInHorizontally { width -> width / 2 } + fadeIn(animationSpec = tween(300))).togetherWith(
                            slideOutHorizontally { width -> -width / 2 } + fadeOut(animationSpec = tween(300))
                        )
                    } else {
                        (slideInHorizontally { width -> -width / 2 } + fadeIn(animationSpec = tween(300))).togetherWith(
                            slideOutHorizontally { width -> width / 2 } + fadeOut(animationSpec = tween(300))
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                label = "topic_anim"
            ) { visual ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                    border = BorderStroke(1.dp, CyberBorder),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        // Badge telemetry row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(CyanGlow, CircleShape)
                                )
                                Text(
                                    visual.visualType.name + " SCHEMATIC",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = CyanGlow,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            // 3D/Static image toggle button
                            Row(
                                modifier = Modifier
                                    .background(DeepCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .clickable { viewMode3D = !viewMode3D },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (viewMode3D) Icons.Default.PlayArrow else Icons.Default.Info,
                                    contentDescription = "Switch Visual Type",
                                    tint = CyanGlow,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    if (viewMode3D) "3D MODEL" else "STATIC IMAGE",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    color = Color.White
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Visual Viewer
                        Box(
                            modifier = Modifier
                                .weight(1.0f)
                                .fillMaxWidth()
                                .border(0.5.dp, CyberBorder, RoundedCornerShape(16.dp))
                                .background(Color.Black.copy(alpha = 0.4f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (viewMode3D) {
                                Interactive3DVisual(
                                    visualType = visual.visualType,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                AsyncImage(
                                    model = visual.imageUrl,
                                    contentDescription = visual.topic,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Topic Name
                        Text(
                            visual.topic.uppercase(),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        
                        // Summary Scrollable content
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.48f)
                        ) {
                            val contentScroll = rememberScrollState()
                            Text(
                                text = visual.summary,
                                fontSize = 11.sp,
                                color = LightGreyText,
                                lineHeight = 16.sp,
                                modifier = Modifier.verticalScroll(contentScroll),
                                textAlign = TextAlign.Justify
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "CORE STATUS: CALIBRATED",
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace,
                                color = LightGreyText
                            )
                            if (viewMode3D) {
                                Text(
                                    "✨ DRAG SHAPE TO ROTATE ENGINE ✨",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = CyanGlow
                                )
                            } else {
                                Text(
                                    "📸 TELEMETRY SOURCE PHOTO",
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = CyanGlow
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Dot Navigation and swiping control triggers
        Row(
            modifier = Modifier.padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    val prevIdx = if (activeIndex - 1 < 0) visuals.size - 1 else activeIndex - 1
                    viewModel.selectVisualIndex(prevIdx)
                },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Previous Topic",
                    tint = CyanGlow.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp).rotate(180f)
                )
            }

            // Dots indicators
            visuals.forEachIndexed { idx, _ ->
                val active = idx == activeIndex
                Box(
                    modifier = Modifier
                        .size(if (active) 8.dp else 5.dp)
                        .background(
                            if (active) CyanGlow else LightGreyText.copy(alpha = 0.3f),
                            CircleShape
                        )
                )
            }

            IconButton(
                onClick = {
                    val nextIdx = (activeIndex + 1) % visuals.size
                    viewModel.selectVisualIndex(nextIdx)
                },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Next Topic",
                    tint = CyanGlow.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        
        Text(
            "VISUAL CORE MATRIX [${activeIndex + 1} OF ${visuals.size}] - SWIPE TO SHIFT CORE",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            color = LightGreyText.copy(alpha = 0.7f)
        )
    }
}

@Composable
fun Interactive3DVisual(
    visualType: VisualType,
    modifier: Modifier = Modifier
) {
    var angleX by remember { mutableStateOf(0f) }
    var angleY by remember { mutableStateOf(0f) }

    val infiniteTransition = rememberInfiniteTransition()
    val autoRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin_automaton"
    )

    // Cached geometric coordinate points
    val starPoints = remember {
        List(100) {
            val u = Math.random().toFloat()
            val v = Math.random().toFloat()
            val r = (50f + Math.random().toFloat() * 60f)
            val theta = u * 2.0f * Math.PI.toFloat()
            val phi = kotlin.math.acos(2.0f * v - 1.0f)
            Triple(
                r * kotlin.math.sin(phi) * kotlin.math.cos(theta),
                r * kotlin.math.sin(phi) * kotlin.math.sin(theta),
                r * kotlin.math.cos(phi)
            )
        }
    }

    val pointsHelixA = remember {
        List(24) { i ->
            val angle = i * 0.5f
            val x = 35f * kotlin.math.cos(angle)
            val y = (i - 12) * 10f
            val z = 35f * kotlin.math.sin(angle)
            Triple(x, y, z)
        }
    }

    val pointsHelixB = remember {
        List(24) { i ->
            val angle = i * 0.5f + Math.PI.toFloat()
            val x = 35f * kotlin.math.cos(angle)
            val y = (i - 12) * 10f
            val z = 35f * kotlin.math.sin(angle)
            Triple(x, y, z)
        }
    }

    val tesseractVertices = remember {
        listOf(
            Triple(-45f, -45f, -45f), Triple(45f, -45f, -45f),
            Triple(45f, 45f, -45f), Triple(-45f, 45f, -45f),
            Triple(-45f, -45f, 45f), Triple(45f, -45f, 45f),
            Triple(45f, 45f, 45f), Triple(-45f, 45f, 45f),
            Triple(-22f, -22f, -22f), Triple(22f, -22f, -22f),
            Triple(22f, 22f, -22f), Triple(-22f, 22f, -22f),
            Triple(-22f, -22f, 22f), Triple(22f, -22f, 22f),
            Triple(22f, 22f, 22f), Triple(-22f, 22f, 22f)
        )
    }

    val tesseractEdges = remember {
        listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 0,
            4 to 5, 5 to 6, 6 to 7, 7 to 4,
            0 to 4, 1 to 5, 2 to 6, 3 to 7,
            8 to 9, 9 to 10, 10 to 11, 11 to 8,
            12 to 13, 13 to 14, 14 to 15, 15 to 12,
            8 to 12, 9 to 13, 10 to 14, 11 to 15,
            0 to 8, 1 to 9, 2 to 10, 3 to 11,
            4 to 12, 5 to 13, 6 to 14, 7 to 15
        )
    }

    val synapticPoints = remember {
        List(35) {
            val u = Math.random().toFloat()
            val v = Math.random().toFloat()
            val theta = u * 2.0f * Math.PI.toFloat()
            val phi = kotlin.math.acos(2.0f * v - 1.0f)
            val r = 65f
            Triple(
                r * kotlin.math.sin(phi) * kotlin.math.cos(theta),
                r * kotlin.math.sin(phi) * kotlin.math.sin(theta),
                r * kotlin.math.cos(phi)
            )
        }
    }

    val activeRotX = Math.toRadians((angleY).toDouble())
    val activeRotY = Math.toRadians((angleX + autoRotation).toDouble())

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    angleX += dragAmount.x * 0.4f
                    angleY -= dragAmount.y * 0.4f
                }
            }
    ) {
        val centerX = size.width / 2
        val centerY = size.height / 2

        val project: (Triple<Float, Float, Float>) -> Triple<Float, Float, Float> = { pt ->
            val y1 = pt.second * kotlin.math.cos(activeRotX).toFloat() - pt.third * kotlin.math.sin(activeRotX).toFloat()
            val z1 = pt.second * kotlin.math.sin(activeRotX).toFloat() + pt.third * kotlin.math.cos(activeRotX).toFloat()
            val x2 = pt.first * kotlin.math.cos(activeRotY).toFloat() - z1 * kotlin.math.sin(activeRotY).toFloat()
            val z2 = pt.first * kotlin.math.sin(activeRotY).toFloat() + z1 * kotlin.math.cos(activeRotY).toFloat()

            val d = 260f
            val scale = d / (d + z2)
            Triple(centerX + x2 * scale, centerY + y1 * scale, z2)
        }

        when (visualType) {
            VisualType.STARFIELD -> {
                starPoints.forEach { pt ->
                    val p = project(pt)
                    val alpha = ((130f - p.third) / 260f).coerceIn(0.1f, 1f)
                    val radius = (3.5f * (130f - p.third) / 180f).coerceAtLeast(1.2f).dp.toPx()
                    drawCircle(
                        color = CyanGlow.copy(alpha = alpha),
                        radius = radius,
                        center = androidx.compose.ui.geometry.Offset(p.first, p.second)
                    )
                }
            }

            VisualType.DNA -> {
                val projA = pointsHelixA.map { project(it) }
                val projB = pointsHelixB.map { project(it) }

                for (i in projA.indices) {
                    val pA = projA[i]
                    val pB = projB[i]
                    val alpha = ((130f - (pA.third + pB.third)/2) / 260f).coerceIn(0.15f, 0.9f)
                    drawLine(
                        color = CyanGlow.copy(alpha = alpha),
                        start = androidx.compose.ui.geometry.Offset(pA.first, pA.second),
                        end = androidx.compose.ui.geometry.Offset(pB.first, pB.second),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                for (i in 0 until projA.size - 1) {
                    drawLine(
                        color = CyanGlow,
                        start = androidx.compose.ui.geometry.Offset(projA[i].first, projA[i].second),
                        end = androidx.compose.ui.geometry.Offset(projA[i+1].first, projA[i+1].second),
                        strokeWidth = 1.8.dp.toPx()
                    )
                    drawLine(
                        color = OrangeFlame,
                        start = androidx.compose.ui.geometry.Offset(projB[i].first, projB[i].second),
                        end = androidx.compose.ui.geometry.Offset(projB[i+1].first, projB[i+1].second),
                        strokeWidth = 1.8.dp.toPx()
                    )
                }

                projA.forEach { p ->
                    drawCircle(color = CyanGlow, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(p.first, p.second))
                }
                projB.forEach { p ->
                    drawCircle(color = OrangeFlame, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(p.first, p.second))
                }
            }

            VisualType.TESSERACT -> {
                val projected = tesseractVertices.map { project(it) }
                tesseractEdges.forEach { edge ->
                    val p1 = projected[edge.first]
                    val p2 = projected[edge.second]
                    val alpha = ((130f - (p1.third + p2.third)/2) / 260f).coerceIn(0.15f, 1f)
                    drawLine(
                        color = if (edge.first >= 8 && edge.second >= 8) OrangeFlame.copy(alpha = alpha) else CyanGlow.copy(alpha = alpha),
                        start = androidx.compose.ui.geometry.Offset(p1.first, p1.second),
                        end = androidx.compose.ui.geometry.Offset(p2.first, p2.second),
                        strokeWidth = if (edge.first < 8 && edge.second < 8) 1.5.dp.toPx() else 1.dp.toPx()
                    )
                }
                projected.forEachIndexed { i, p ->
                    drawCircle(color = if (i >= 8) OrangeFlame else CyanGlow, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(p.first, p.second))
                }
            }

            VisualType.MATRIX -> {
                val projected = synapticPoints.map { project(it) }
                for (i in projected.indices) {
                    for (j in i + 1 until projected.size) {
                        val p1 = projected[i]
                        val p2 = projected[j]
                        val dx = synapticPoints[i].first - synapticPoints[j].first
                        val dy = synapticPoints[i].second - synapticPoints[j].second
                        val dz = synapticPoints[i].third - synapticPoints[j].third
                        val realDist = kotlin.math.sqrt(dx*dx + dy*dy + dz*dz)

                        if (realDist < 55f) {
                            val alpha = ((130f - (p1.third + p2.third)/2) / 2200f * (55f - realDist)/55f).coerceIn(0.04f, 0.65f)
                            drawLine(
                                color = CyanGlow.copy(alpha = alpha),
                                start = androidx.compose.ui.geometry.Offset(p1.first, p1.second),
                                end = androidx.compose.ui.geometry.Offset(p2.first, p2.second),
                                strokeWidth = 0.6.dp.toPx()
                            )
                        }
                    }
                }
                projected.forEach { p ->
                    drawCircle(color = CyanGlow, radius = 2.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(p.first, p.second))
                }
            }

            VisualType.ATOM -> {
                // Central heavy reactor nucleus sphere
                drawCircle(color = OrangeFlame, radius = 10.dp.toPx(), center = androidx.compose.ui.geometry.Offset(centerX, centerY))
                drawCircle(color = CyanGlow.copy(alpha = 0.35f), radius = 16.dp.toPx(), center = androidx.compose.ui.geometry.Offset(centerX, centerY))

                // Standard orbits
                val trails = listOf(
                    List(36) { idx ->
                        val p = idx * 2f * Math.PI.toFloat() / 36f
                        val r = 65f
                        Triple(r * kotlin.math.cos(p), r * kotlin.math.sin(p) * 0.3f, r * kotlin.math.sin(p) * 0.9f)
                    },
                    List(36) { idx ->
                        val p = idx * 2f * Math.PI.toFloat() / 36f
                        val r = 65f
                        Triple(-r * kotlin.math.sin(p) * 0.3f, r * kotlin.math.cos(p), r * kotlin.math.sin(p) * 0.9f)
                    },
                    List(36) { idx ->
                        val p = idx * 2f * Math.PI.toFloat() / 36f
                        val r = 65f
                        Triple(r * kotlin.math.cos(p) * 0.7f, r * kotlin.math.sin(p) * 0.7f, -r * kotlin.math.cos(p) * 0.4f)
                    }
                )

                trails.forEach { trail ->
                    val proj = trail.map { project(it) }
                    for (i in 0 until proj.size - 1) {
                        val p1 = proj[i]
                        val p2 = proj[i+1]
                        val alpha = ((130f - (p1.third + p2.third)/2) / 260f).coerceIn(0.12f, 0.65f)
                        drawLine(
                            color = CyanGlow.copy(alpha = alpha),
                            start = androidx.compose.ui.geometry.Offset(p1.first, p1.second),
                            end = androidx.compose.ui.geometry.Offset(p2.first, p2.second),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }
                }

                // Electron tracker pulse paths
                val frameTime = (System.currentTimeMillis() % 3000) / 3000f
                trails.forEachIndexed { tIdx, trail ->
                    val posIdx = ((frameTime * trail.size).toInt() + (tIdx * 10)) % trail.size
                    val targetPt = trail[posIdx]
                    val p = project(targetPt)
                    drawCircle(
                        color = if (tIdx == 1) OrangeFlame else CyanGlow,
                        radius = (4f * (130f - p.third) / 180f).coerceAtLeast(2f).dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(p.first, p.second)
                    )
                }
            }
        }
    }
}


// ======================== MEMORY  TAB SCREEN ========================
@Composable
fun MemoryMatrixTabScreen(viewModel: JarvisViewModel) {
    val memories by viewModel.memories.collectAsState()
    var searchStr by remember { mutableStateOf("") }
    
    var factInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("General") }
    val categories = listOf("General", "Personal", "Work", "Tech", "Business", "Reminders")

    val keyboardController = LocalSoftwareKeyboardController.current

    val filteredMemories = memories.filter {
        it.fact.contains(searchStr, ignoreCase = true) || it.category.contains(searchStr, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Core Self-Education Manual Matrix Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("educate_field_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "EDUCATE CONTEXT CORE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = CyanGlow,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Formulate customized facts, tasks, meeting notes, personal items, or general reminders that Jarvis can memorize and reference live.",
                        fontSize = 11.sp,
                        color = LightGreyText,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    TextField(
                        value = factInput,
                        onValueChange = { 
                            factInput = it 
                            viewModel.setUserTyping(it.trim().isNotEmpty())
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.5.dp, CyberBorder, RoundedCornerShape(8.dp))
                            .onFocusChanged { focusState ->
                                viewModel.setUserTyping(focusState.isFocused || factInput.trim().isNotEmpty())
                            }
                            .testTag("fact_learning_input"),
                        placeholder = { Text("e.g., John's business meeting is tomorrow at 4 PM", fontSize = 12.sp, color = LightGreyText) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Black.copy(alpha = 0.2f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.2f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.Gray,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Horizontal scrolling categories
                    Text("CATEGORY SPECIFICATION", fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = Color.Gray)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val rowCategories = categories.take(3)
                        rowCategories.forEach { cat ->
                            AssistChip(
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 10.sp) },
                                colors = AssistChipDefaults.assistChipColors(
                                    labelColor = if (selectedCategory == cat) Color(0xFF0F1115) else LightGreyText,
                                    containerColor = if (selectedCategory == cat) CyanGlow else Color.Transparent
                                ),
                                border = BorderStroke(0.5.dp, CyberBorder)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val rowCategories2 = categories.drop(3)
                        rowCategories2.forEach { cat ->
                            AssistChip(
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 10.sp) },
                                colors = AssistChipDefaults.assistChipColors(
                                    labelColor = if (selectedCategory == cat) Color(0xFF0F1115) else LightGreyText,
                                    containerColor = if (selectedCategory == cat) CyanGlow else Color.Transparent
                                ),
                                border = BorderStroke(0.5.dp, CyberBorder)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (factInput.trim().isNotEmpty()) {
                                viewModel.addManualMemory(factInput, selectedCategory)
                                factInput = ""
                                keyboardController?.hide()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .testTag("btn_save_fact"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepCyan),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("INITIATE MATRIX EDUCATION", color = CyanGlow, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Search Bar block
        item {
            TextField(
                value = searchStr,
                onValueChange = { 
                    searchStr = it 
                    viewModel.setUserTyping(it.trim().isNotEmpty())
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, CyberBorder, RoundedCornerShape(12.dp))
                    .onFocusChanged { focusState ->
                        viewModel.setUserTyping(focusState.isFocused || searchStr.trim().isNotEmpty())
                    }
                    .testTag("memory_search_input"),
                placeholder = { Text("Search learned intelligence...", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = LightGreyText) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Live Search") },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = CyberDarkCard,
                    unfocusedContainerColor = CyberDarkCard,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.Gray,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                shape = RoundedCornerShape(12.dp)
            )
        }

        // Section header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "STORED LEARNING VECTORS (${filteredMemories.size})",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.Bold
                )
                if (memories.isNotEmpty()) {
                    Text(
                        text = "WIPE COGNITION",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = OrangeFlame,
                        modifier = Modifier
                            .clickable { viewModel.clearHistory() }
                            .padding(4.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Matrix items block
        if (filteredMemories.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Text(
                        text = "No scientific facts matched in Jarvis memory. Standard parameters will be obtained from system pre-trained instructions.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color.DarkGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            items(filteredMemories) { memory ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
                    border = BorderStroke(0.5.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1.0f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = memory.category.uppercase(),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    color = CyanGlow,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(DeepCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = memory.fact,
                                fontSize = 12.sp,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        IconButton(
                            onClick = { viewModel.deleteMemoryItem(memory.id) }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Erase fact",
                                tint = OrangeFlame,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


// ======================== SYSTEM TUNING / SETTINGS TAB SCREEN ========================
@Composable
fun SystemTuningTabScreen(viewModel: JarvisViewModel) {
    val voicePitch by viewModel.voicePitch.collectAsState()
    val voiceRate by viewModel.voiceRate.collectAsState()
    val bgRunEnabled by viewModel.backgroundRun.collectAsState()
    val jetBlackMode by viewModel.jetBlackMode.collectAsState()
    val lowPowerMode by viewModel.lowPowerMode.collectAsState()
    val maxWords by viewModel.maxWords.collectAsState()
    val systemInstruction by viewModel.systemInstruction.collectAsState()

    var customDirectiveInput by remember(systemInstruction) { mutableStateOf(systemInstruction) }
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = "JARVIS SYSTEM TELEMETRY",
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            color = CyanGlow,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // --- SECTION 1: STANDBY & GENERAL SYSTEMS ---
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            val floatingOverlayEnabled by viewModel.floatingOverlayEnabled.collectAsState()
            val context = LocalContext.current

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "CORE SYSTEM STATUS",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = CyanGlow,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))

                // Switch for Standby Background execution
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.0f)) {
                        Text("Active Standby Module", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Runs Jarvis in the system background using low power standby notification channels.",
                            fontSize = 10.sp,
                            color = LightGreyText,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = bgRunEnabled,
                        onCheckedChange = { viewModel.setBackgroundRun(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyanGlow,
                            checkedTrackColor = DeepCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("switch_bg_standby")
                    )
                }

                Divider(color = CyberBorder, modifier = Modifier.padding(vertical = 12.dp))

                // Switch for Continuous Auto-Listening AI
                val autoListeningEnabled by viewModel.autoListeningEnabled.collectAsState()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.0f)) {
                        Text("Continuous Auto Listening", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Keeps Jarvis continuously listening and active. When minimized, Jarvis continues monitoring in the background for active hands-free queries.",
                            fontSize = 10.sp,
                            color = LightGreyText,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = autoListeningEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.RECORD_AUDIO
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                viewModel.showToast("Sir, please permit microphone access first.")
                            } else {
                                viewModel.setAutoListeningEnabled(enabled)
                                if (enabled) {
                                    viewModel.showToast("Continuous standby listen matrix initializing...")
                                } else {
                                    viewModel.showToast("Standby continuous listening suspended.")
                                }
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyanGlow,
                            checkedTrackColor = DeepCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("switch_auto_listening")
                    )
                }

                Divider(color = CyberBorder, modifier = Modifier.padding(vertical = 12.dp))

                // Switch for Floating Draggable Overlay Window
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.0f)) {
                        Text("Floating System Widget", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Displays Tony Stark's glowing Jarvis Arc Reactor on your Android home screen as a draggable floating bubble when minimized.",
                            fontSize = 10.sp,
                            color = LightGreyText,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = floatingOverlayEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !Settings.canDrawOverlays(context)) {
                                try {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                    viewModel.showToast("Sir, please enable Draw Over Other Apps permission for Jarvis.")
                                } catch (e: Exception) {
                                    val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                                    context.startActivity(intent)
                                }
                            } else {
                                viewModel.setFloatingOverlayEnabled(enabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyanGlow,
                            checkedTrackColor = DeepCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("switch_floating_widget")
                    )
                }

                Divider(color = CyberBorder, modifier = Modifier.padding(vertical = 12.dp))

                // Switch for Jet Black (battery saver screen)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.0f)) {
                        Text("OLED Eco Black Palette", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Forces deep true black values in contrast to normal dark theme to maximize OLED panel battery life.",
                            fontSize = 10.sp,
                            color = LightGreyText,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = jetBlackMode,
                        onCheckedChange = { viewModel.setJetBlackMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyanGlow,
                            checkedTrackColor = DeepCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("switch_jetblack")
                    )
                }

                Divider(color = CyberBorder, modifier = Modifier.padding(vertical = 12.dp))

                // Switch for Low Power optimization Mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1.0f)) {
                        Text("Low Power Efficiency Mode", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(
                            "Constrains response loops, scales down synthesis processing, and terminates background layout operations.",
                            fontSize = 10.sp,
                            color = LightGreyText,
                            lineHeight = 14.sp
                        )
                    }
                    Switch(
                        checked = lowPowerMode,
                        onCheckedChange = { viewModel.setLowPowerMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = CyanGlow,
                            checkedTrackColor = DeepCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("switch_lowpower")
                    )
                }
            }
        }

        // --- SECTION 2: VOCAL / TTS TUNING ---
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "JARVIS VOCAL COGNITION TUNING",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = CyanGlow,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Vocal pitch slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("AI Pitch Factor", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.LightGray)
                    Text(String.format(Locale.US, "%.2f Hz", voicePitch), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = CyanGlow)
                }
                Slider(
                    value = voicePitch,
                    onValueChange = { viewModel.setVoicePitch(it) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = CyanGlow, activeTrackColor = CyanGlow),
                    modifier = Modifier.testTag("slider_pitch")
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Vocal speed rate slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("AI Vocal Delivery Rate", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.LightGray)
                    Text(String.format(Locale.US, "%.2f IPS", voiceRate), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = CyanGlow)
                }
                Slider(
                    value = voiceRate,
                    onValueChange = { viewModel.setVoiceRate(it) },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = CyanGlow, activeTrackColor = CyanGlow),
                    modifier = Modifier.testTag("slider_rate")
                )

                Divider(color = CyberBorder, modifier = Modifier.padding(vertical = 12.dp))

                // Max token / response words slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Max Word Limit per Query", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = Color.LightGray)
                    Text("$maxWords words", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = OrangeFlame)
                }
                Slider(
                    value = maxWords.toFloat(),
                    onValueChange = { viewModel.setMaxWords(it.toInt()) },
                    valueRange = 40f..300f,
                    colors = SliderDefaults.colors(thumbColor = CyanGlow, activeTrackColor = CyanGlow),
                    modifier = Modifier.testTag("slider_words")
                )
            }
        }

        // --- SECTION 3: SYSTEM DIRECTIVES ---
        Card(
            colors = CardDefaults.cardColors(containerColor = CyberDarkCard),
            border = BorderStroke(1.dp, CyberBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    "PRIMARY INTELLECT DIRECTIVE",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = CyanGlow,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))

                TextField(
                    value = customDirectiveInput,
                    onValueChange = { 
                        customDirectiveInput = it 
                        viewModel.setUserTyping(it.trim().isNotEmpty())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .border(0.5.dp, CyberBorder, RoundedCornerShape(8.dp))
                        .onFocusChanged { focusState ->
                            viewModel.setUserTyping(focusState.isFocused || customDirectiveInput.trim().isNotEmpty())
                        }
                        .testTag("directive_input"),
                    textStyle = TextStyle(fontSize = 11.sp, fontFamily = FontFamily.SansSerif, color = Color.White),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Black.copy(alpha = 0.2f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.2f),
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (customDirectiveInput.trim().isNotEmpty()) {
                            viewModel.setSystemInstruction(customDirectiveInput)
                            focusManager.clearFocus()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("btn_save_directive"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16251A)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("SAVE COGNITIVE DIRECTIVES", color = Color(0xFF81C784), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        customDirectiveInput = JarvisRepository.DEFAULT_INSTRUCTION
                        viewModel.setSystemInstruction(JarvisRepository.DEFAULT_INSTRUCTION)
                        focusManager.clearFocus()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .testTag("btn_reset_directive"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2C1E20)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("RESET COGNITIVE STANDARDS", color = Color(0xFFE57373), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
