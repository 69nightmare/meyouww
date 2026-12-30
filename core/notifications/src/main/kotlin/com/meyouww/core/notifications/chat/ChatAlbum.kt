package com.meyouww.core.notifications.chat

import com.meyouww.core.calls.CallAlbum
import com.meyouww.core.chat.ChatRepository
import com.meyouww.core.data.common.Outcome
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Inject

/** Photos made in a call go into the chat the same way as any other photo. */
class ChatAlbum @Inject constructor(private val chat: ChatRepository) : CallAlbum {
    override suspend fun keep(peer: String, name: String, picture: File, width: Int, height: Int, thumb: ByteArray?): Boolean {
        val conversation = (chat.openWith(peer, name) as? Outcome.Success)?.value ?: return false
        return chat.sendFile(conversation.id, picture, "image/jpeg", "Whity photo booth.jpg", width, height, null, thumb) != null
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ChatAlbumModule {
    @Binds
    abstract fun album(impl: ChatAlbum): CallAlbum
}
