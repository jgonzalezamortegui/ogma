package app.ogma.feature.record

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface RecordModule {
    @Binds fun silencer(impl: PlayerSilencer): Silencer
}
