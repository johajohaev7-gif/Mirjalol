package uz.mirjalol.app.feature.eye

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Bir lahzada ko'rilgan narsalar. */
data class LiveSeen(
    val faces: Int = 0,
    val smiling: Boolean = false,
    val labels: List<String> = emptyList(),
    val text: String = "",
    val fps: Float = 0f,
) {
    /** Odam o'qiydigan qisqa matn. */
    fun summary(): String {
        val parts = mutableListOf<String>()
        if (faces > 0) parts += (if (faces == 1) "1 odam" else "$faces odam") + if (smiling) " (jilmayyapti)" else ""
        if (labels.isNotEmpty()) parts += labels.joinToString(", ")
        if (text.isNotBlank()) parts += "yozuv: «${text.take(80)}»"
        return if (parts.isEmpty()) "aniq narsa ko'rinmayapti" else parts.joinToString(" · ")
    }
}

/**
 * Tezkor ko'z: har kadrni telefon ichidagi kichik modellar (ML Kit) bilan tekshiradi.
 * Yuz, narsa va yozuvni soniyasiga bir necha marta aniqlaydi. Internet kerak emas.
 */
class LiveEye : ImageAnalysis.Analyzer {
    private val _seen = MutableStateFlow(LiveSeen())
    val seen: StateFlow<LiveSeen> = _seen.asStateFlow()

    private val faces = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .build(),
    )
    private val labeler = ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.65f).build())
    private val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var lastText = 0L
    private var lastTextValue = ""
    private var lastFrame = 0L

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(proxy: ImageProxy) {
        val media = proxy.image ?: run { proxy.close(); return }
        val img = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
        val now = System.currentTimeMillis()
        val faceTask = faces.process(img)
        val labelTask = labeler.process(img)
        val textTask: Task<Text>? = if (now - lastText > 1500) { lastText = now; reader.process(img) } else null
        Tasks.whenAllComplete(listOfNotNull(faceTask, labelTask, textTask)).addOnCompleteListener {
            val f: List<Face> = if (faceTask.isSuccessful) faceTask.result else emptyList()
            val l: List<ImageLabel> = if (labelTask.isSuccessful) labelTask.result else emptyList()
            if (textTask != null) {
                lastTextValue = if (textTask.isSuccessful) textTask.result.text.replace('\n', ' ').trim() else ""
            }
            val fps = if (lastFrame > 0) 1000f / (now - lastFrame).coerceAtLeast(1) else 0f
            lastFrame = now
            _seen.value = LiveSeen(
                faces = f.size,
                smiling = f.any { (it.smilingProbability ?: 0f) > 0.7f },
                labels = l.sortedByDescending { it.confidence }.mapNotNull { LabelsUz.translate(it.text, it.confidence) }.distinct().take(5),
                text = lastTextValue,
                fps = fps,
            )
            proxy.close()
        }
    }

    fun close() {
        faces.close(); labeler.close(); reader.close()
    }
}

/** ML Kit inglizcha nomlarini o'zbekchaga o'giradi; mavhum so'zlarni tashlab yuboradi. */
object LabelsUz {
    private val skip = setOf(
        "fun", "cool", "pattern", "interaction", "event", "competition", "leisure", "smile", "selfie", "musical",
        "sitting", "standing", "room", "textile", "metal", "wood", "plastic", "darkness", "pier", "flesh", "skin",
        "eyelash", "eyebrow", "lip", "nose", "ear", "forehead", "chin", "cheek", "neck", "tooth", "mouth", "person",
    )
    private val map = mapOf(
        "hand" to "qo'l", "glasses" to "ko'zoynak", "sunglasses" to "quyosh ko'zoynagi", "hair" to "soch", "beard" to "soqol",
        "moustache" to "mo'ylov", "hat" to "shlyapa", "cap" to "kepka", "jacket" to "kurtka", "shirt" to "ko'ylak",
        "jersey" to "futbolka", "t-shirt" to "futbolka", "shoe" to "oyoq kiyim", "bag" to "sumka", "handbag" to "qo'l sumkasi",
        "mobile phone" to "telefon", "cell phone" to "telefon", "computer" to "kompyuter", "laptop" to "noutbuk",
        "monitor" to "monitor", "television" to "televizor", "screen" to "ekran", "keyboard" to "klaviatura", "mouse" to "sichqoncha",
        "table" to "stol", "desk" to "yozuv stoli", "chair" to "stul", "couch" to "divan", "bed" to "karavot", "furniture" to "mebel",
        "lamp" to "chiroq", "curtain" to "parda", "window" to "deraza", "door" to "eshik", "shelf" to "javon", "clock" to "soat",
        "cup" to "piyola", "mug" to "krujka", "bottle" to "shisha", "food" to "ovqat", "bread" to "non", "fruit" to "meva",
        "vegetable" to "sabzavot", "drink" to "ichimlik", "tea" to "choy", "coffee" to "qahva", "cake" to "tort",
        "car" to "mashina", "vehicle" to "transport", "bicycle" to "velosiped", "motorcycle" to "mototsikl", "bus" to "avtobus",
        "road" to "yo'l", "building" to "bino", "house" to "uy", "sky" to "osmon", "cloud" to "bulut", "tree" to "daraxt",
        "plant" to "o'simlik", "flower" to "gul", "grass" to "o't", "water" to "suv", "snow" to "qor", "sunset" to "quyosh botishi",
        "dog" to "it", "cat" to "mushuk", "bird" to "qush", "horse" to "ot", "animal" to "hayvon",
        "book" to "kitob", "paper" to "qog'oz", "pen" to "ruchka", "toy" to "o'yinchoq", "ball" to "to'p",
        "baby" to "chaqaloq", "child" to "bola", "flag" to "bayroq", "money" to "pul", "watch" to "qo'l soati",
        "jewelry" to "taqinchoq", "musical instrument" to "cholg'u asbobi", "guitar" to "gitara", "camera" to "kamera",
        "headphones" to "quloqchin", "cushion" to "yostiq", "carpet" to "gilam", "wall" to "devor", "ceiling" to "ship",
        "kitchen" to "oshxona", "bathroom" to "hammom", "stairs" to "zinapoya", "mirror" to "oyna",
    )

    fun translate(label: String, confidence: Float): String? {
        val k = label.lowercase()
        if (k in skip) return null
        return map[k] ?: if (confidence >= 0.8f) k else null
    }
}
