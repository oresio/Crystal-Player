package com.crystalplayer.tv.ui.settings

enum class SettingsSection { ACCOUNT, PLAYBACK, AUDIO_SUBTITLES, METADATA_EPG, NETWORK_STORAGE, ABOUT }

data class SettingOptionRow(
    val id: String, val title: String, val valueText: String,
    val isDestructive: Boolean = false, val isActionable: Boolean = true
)

fun optionsForSection(
    section: SettingsSection, username: String, serverHost: String,
    accountStatus: String, cacheSizeText: String, appVersion: String, flavorName: String
): List<SettingOptionRow> = when (section) {
    SettingsSection.ACCOUNT -> listOf(
        SettingOptionRow("host","Servidor Xtream",serverHost,false,false),
        SettingOptionRow("user","Utilizador",username,false,false),
        SettingOptionRow("status","Estado da Subscrição",accountStatus,false,false),
        SettingOptionRow("refresh_auth","Atualizar Sessão","Sincronizar"),
        SettingOptionRow("logout","Terminar Sessão","Limpar dados",true)
    )
    SettingsSection.PLAYBACK -> listOf(
        SettingOptionRow("resize","Modo de Ecrã","Fit"),
        SettingOptionRow("buffer_live","Buffer Live TV","Moderado"),
        SettingOptionRow("resume","Retomar Reprodução","Ativo")
    )
    SettingsSection.AUDIO_SUBTITLES -> listOf(
        SettingOptionRow("audio_lang","Áudio Preferido","Idioma do dispositivo"),
        SettingOptionRow("sub_lang","Legendas Preferidas","Idioma do dispositivo"),
        SettingOptionRow("sub_enabled","Legendas Automáticas","Ativo")
    )
    SettingsSection.METADATA_EPG -> listOf(
        SettingOptionRow("epg_cache","Cache EPG","5 min"),
        SettingOptionRow("tmdb_enrich","Enriquecimento TMDb/OMDb","Ativo"),
        SettingOptionRow("reload_epg","Forçar Atualização EPG","Executar"),
        SettingOptionRow("reload_catalog","Atualizar Catálogo Xtream","Executar")
    )
    SettingsSection.NETWORK_STORAGE -> listOf(
        SettingOptionRow("cache_size","Tamanho da Cache",cacheSizeText,false,false),
        SettingOptionRow("clear_cache","Limpar Cache","Libertar espaço"),
        SettingOptionRow("test_conn","Testar Ligação Xtream","Verificar")
    )
    SettingsSection.ABOUT -> listOf(
        SettingOptionRow("version","Versão",appVersion,false,false),
        SettingOptionRow("flavor","Compilação",flavorName.uppercase(),false,false),
        SettingOptionRow("api","Compatibilidade","Android TV / Fire OS 8 (API 23+)",false,false),
        SettingOptionRow("session","Sessão","Ativa",false,false)
    )
}