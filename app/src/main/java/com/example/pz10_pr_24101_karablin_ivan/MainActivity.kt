package com.example.pz10_pr_24101_karablin_ivan


import android.Manifest
import android.R.attr.onClick
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsActions.OnClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GalleryScreen()
        }
    }
}

@Composable
fun GalleryScreen() {
    val context = LocalContext.current

    var mediaList by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var hasPermission by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var actionTarget by remember { mutableStateOf<MediaEntry?>(null) }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        actionTarget = null
    }
    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
        onResult =  { success->
            if(success){
                scope.launch{
                    pendingUri?.let { finalizePhotoOrVideo(context,it,true) }
                }
            }
            else {
                scope.launch{
                    pendingUri?.let {deleteDraft(context,it)}
                }
            }

        }
    )

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { success ->
            if (success) {
                scope.launch {
                    pendingUri?.let { finalizePhotoOrVideo(context, it, false) }
                }
            } else {
                scope.launch {
                    pendingUri?.let { deleteDraft(context, it) }
                }
            }
        }
    )

    fun requiredPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= 34 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= 33 -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun checkPermission(): Boolean =
        requiredPermissions().any { permission ->
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, permission
            ) == PackageManager.PERMISSION_GRANTED
        }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkPermission()
    }

    LaunchedEffect(Unit) {
        hasPermission = checkPermission()
        if (!hasPermission) permissionLauncher.launch(requiredPermissions())
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) mediaList = loadMedia(context)
    }
    DisposableEffect(lifecycleOwner, hasPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasPermission) {
                scope.launch {
                    mediaList = loadMedia(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }


    val filteredMedia = when (selectedTab) {
        1 -> mediaList.filter { !it.isVideo }
        2 -> mediaList.filter { it.isVideo }
        else -> mediaList
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Моя галерея",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(16.dp))
            Button(onClick = {
                val uri = createPhotoOrVideoUri(context, false)
                pendingUri = uri
                cameraLauncher.launch(uri)
            }) {
                Text("Сделать фото")
            }
            Spacer(modifier = Modifier.width(16.dp))
            Button(onClick ={
                val uri = createPhotoOrVideoUri(context, true)
                pendingUri = uri
                videoLauncher.launch(uri)

            })
            {Text("Сделать видео")}
        }
        Spacer(modifier = Modifier.height(12.dp))

        TabRow(selectedTabIndex = selectedTab) {
            listOf("Все", "Фото", "Видео").forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (!hasPermission) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Нет доступа к фотографиям и видео")
                Button(onClick = { permissionLauncher.launch(requiredPermissions()) }) {
                    Text("Предоставить доступ")
                }
            }
        } else if (filteredMedia.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Медиафайлы не найдены")
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(items = filteredMedia, key = { it.id }) { item ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .combinedClickable (
                                onClick =
                                    {
                                        if (item.isVideo) {
                                            val intent = Intent(
                                                Intent.ACTION_VIEW, item.uri
                                            ).apply {
                                                setDataAndType(item.uri, "video/*")
                                            }
                                            context.startActivity(intent)
                                        } else {
                                            selectedImage = item.uri
                                        }
                                    },
                                onLongClick = {actionTarget = item}
                            )
                    ) {
                        AsyncImage(
                            model = item.uri,
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (item.isVideo) {
                            Text(
                                text = "▶",
                                fontSize = 28.sp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }
    }

    selectedImage?.let { uri ->
        AlertDialog(
            onDismissRequest = { selectedImage = null },
            confirmButton = {
                TextButton(onClick = { selectedImage = null }) { Text("Закрыть") }
            },
            text = {
                AsyncImage(
                    model = uri,
                    contentDescription = "Фото",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 500.dp)
                )
            }
        )
    }

    actionTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text(entry.name) },
            text = { Text("Скопировать файл или удалить его из галереи?") },
            confirmButton = {
                Row(horizontalArrangement =  Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = {
                        copyMedia(context, entry)
                        actionTarget = null
                        scope.launch {
                            mediaList = withContext(Dispatchers.IO) { loadMedia(context) }
                        }
                    }) { Text("Скопировать") }

                    TextButton(onClick = {
                        val pi = MediaStore.createDeleteRequest(
                            context.contentResolver,
                            listOf(entry.uri)
                        )
                        deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    }) { Text("Удалить") }
                }
            },
            dismissButton = {
                TextButton(onClick = { actionTarget = null }) { Text("Отмена") }
            }
        )
    }
}
