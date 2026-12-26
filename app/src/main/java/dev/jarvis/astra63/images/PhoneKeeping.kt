package dev.jarvis.astra63.images

import android.content.Context
import android.content.Intent
import dev.jarvis.astra63.visual.Keeping
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Saves images and films to the phone's photos, and hands them to other apps when the owner asks for that. */
internal class PhoneKeeping(private val context: Context, private val store: ImageStore, private val scope: CoroutineScope) : Keeping {
    override suspend fun save(name: String): Boolean = withContext(Dispatchers.IO) {
        try {
            store.save(context, name)
            true
        } catch (_: IOException) {
            false
        }
    }

    override fun share(name: String) {
        scope.launch {
            val address = try {
                withContext(Dispatchers.IO) { store.address(context, name) }
            } catch (_: IOException) {
                return@launch
            }
            val send = Intent(Intent.ACTION_SEND).setType(store.type(name)).putExtra(Intent.EXTRA_STREAM, address).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, null))
        }
    }
}
