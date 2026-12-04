@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.astrag.mobile.web.presentation.receipts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.astrag.mobile.web.presentation.dashboard.components.currentDate
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSFileManager
import platform.Foundation.NSUUID
import platform.UIKit.*
import platform.Vision.VNImageRequestHandler
import platform.Vision.VNRecognizeTextRequest
import platform.Vision.VNRecognizedText
import platform.Vision.VNRecognizedTextObservation
import platform.darwin.NSObject

private fun getDocumentsDirectory(): String? {
    val paths = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true)
    return paths.firstOrNull() as? String
}

private fun saveImageToDisk(image: UIImage, prefix: String): String? {
    val documentsDir = getDocumentsDirectory() ?: return null
    val imageData = sequenceOf(0.8, 0.6, 0.4, 0.2)
        .mapNotNull { quality -> UIImageJPEGRepresentation(image, quality) }
        .firstOrNull { it.length in 1uL until (10uL * 1024uL * 1024uL) } ?: return null
    val fileName = "${prefix}_${NSUUID().UUIDString}.jpg"
    val filePath = "$documentsDir/$fileName"
    val fileManager = NSFileManager.defaultManager
    return if (fileManager.createFileAtPath(filePath, imageData, null)) filePath else null
}

private fun presentViewController(viewController: UIViewController) {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController
        ?: UIApplication.sharedApplication.windows.firstOrNull()?.let { (it as? UIWindow)?.rootViewController }
    
    var topController = root
    while (topController?.presentedViewController != null) {
        topController = topController.presentedViewController
    }
    topController?.presentViewController(viewController, animated = true, completion = null)
}

private class ImagePickerDelegate(
    private val onImageSelected: (UIImage?) -> Unit
) : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {
    
    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>
    ) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        onImageSelected(image)
        picker.dismissViewControllerAnimated(true, completion = null)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        onImageSelected(null)
        picker.dismissViewControllerAnimated(true, completion = null)
    }
}

@Composable
actual fun rememberReceiptScanner(
    onResult: (ReceiptOcrResult?) -> Unit
): () -> Unit {
    val currentOnResult by rememberUpdatedState(onResult)
    val delegate = remember {
        ImagePickerDelegate { image ->
            if (image == null) {
                currentOnResult(null)
                return@ImagePickerDelegate
            }
            
            val savedPath = saveImageToDisk(image, "receipt")
            val cgImage = image.CGImage
            if (cgImage == null) {
                currentOnResult(ReceiptOcrResult(vendor = null, date = null, amount = null, rawText = "", imagePath = savedPath))
                return@ImagePickerDelegate
            }
            
            val request = VNRecognizeTextRequest { request, error ->
                if (error != null) {
                    currentOnResult(ReceiptOcrResult(vendor = null, date = null, amount = null, rawText = "", imagePath = savedPath))
                    return@VNRecognizeTextRequest
                }
                
                val results = request?.results as? List<VNRecognizedTextObservation>
                val recognizedText = results?.mapNotNull { observation ->
                    val candidate = observation.topCandidates(1u).firstOrNull() as? VNRecognizedText
                    candidate?.string
                }?.joinToString("\n") ?: ""
                
                val ocrResult = parseReceiptText(recognizedText, currentDate().first)
                currentOnResult(ocrResult.copy(imagePath = savedPath))
            }.apply {
                recognitionLanguages = listOf("tr-TR", "en-US")
            }
            
            try {
                val handler = VNImageRequestHandler(cGImage = cgImage, options = emptyMap<Any?, Any?>())
                handler.performRequests(listOf(request), error = null)
            } catch (e: Exception) {
                currentOnResult(ReceiptOcrResult(vendor = null, date = null, amount = null, rawText = "", imagePath = savedPath))
            }
        }
    }
    
    return {
        val picker = UIImagePickerController().apply {
            this.delegate = delegate
            this.sourceType = if (UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)) {
                UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
            } else {
                UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
            }
        }
        presentViewController(picker)
    }
}

@Composable
actual fun rememberCameraLauncher(
    onResult: (String?) -> Unit
): () -> Unit {
    val currentOnResult by rememberUpdatedState(onResult)
    val delegate = remember {
        ImagePickerDelegate { image ->
            if (image == null) {
                currentOnResult(null)
                return@ImagePickerDelegate
            }
            val savedPath = saveImageToDisk(image, "photo")
            currentOnResult(savedPath)
        }
    }
    
    return {
        val picker = UIImagePickerController().apply {
            this.delegate = delegate
            this.sourceType = if (UIImagePickerController.isSourceTypeAvailable(UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera)) {
                UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
            } else {
                UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary
            }
        }
        presentViewController(picker)
    }
}
