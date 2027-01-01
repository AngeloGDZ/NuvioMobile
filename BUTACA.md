# Butaca

Versión personal modificada de [Nuvio Mobile](https://github.com/NuvioMedia/NuvioMobile). No es la app
oficial ni está afiliada a ella. Mantiene la licencia GPL-3.0 y el crédito a sus autores.

## Cambios (diciembre de 2026)

- Fuentes agrupadas por idioma (Latino, Castellano, Español, Inglés, Subtitulado, Otros, Sin
  identificar) y ordenadas por calidad, en la lista principal y dentro del reproductor.
- El último idioma elegido queda recordado.
- Se puede entrar con una cuenta de Nuvio, mediante su [API pública](https://nuvio.tv/docs/server-api), o usar
  la app sin cuenta. La dirección y la clave pública están en `.github/workflows/butaca.yml`.
- Pestaña "En vivo": canales nacionales desde sus transmisiones oficiales, listas M3U y catálogos de
  addons de tipo `tv` o `channel`. Los canales están en `features/livetv/NationalChannels.kt`.
- "Reproducir la mejor": un toque abre la mejor fuente en el idioma elegido, según los formatos que el
  equipo decodifica y la resolución de su pantalla. Con debrid, primero lo que ya está guardado. Las
  copias grabadas en el cine solo aparecen si no hay otra cosa.
- Si una fuente elegida a mano no abre, prueba hasta 3 más en el mismo idioma y avisa cuál. El cambio
  de fuentes automáticas ya venía en Nuvio.
- Guía de programación en "En vivo" (formato XMLTV): qué dan ahora y qué viene. Incluye una para Chile;
  también lee la que declare cada lista M3U y las que se agreguen. Además, canales recientes.
- Configuración de "En vivo" (engranaje): fuente preferida (YouTube o señal web), que también se elige por
  canal en su menú ⋮; canales ocultos; y una prueba que abre cada canal visible y oculta los que fallan.
  La prueba lee la lista y un trozo del video, sin decodificarlo (`LiveTvCheck.kt`).
- Miniaturas al adelantar en archivos de video directos (Android 8.1 o superior). No en HLS/DASH,
  torrents, Usenet ni TV en vivo.
- Con el volumen ya en 100 %, otro deslizamiento lo sube hasta 200 % (amplificación de hasta 10 dB). El
  modo noche ya venía en Nuvio, en el panel de audio del reproductor.
- La cuenta de Nuvio también sincroniza las listas M3U, las guías, los canales favoritos y ocultos, la fuente preferida y el idioma
  de las fuentes entre equipos con Butaca. **Los enlaces de las listas viajan completos**, incluidos el
  usuario y la clave si los llevan. Los canales recientes no se suben.
- Botón de descarga en la ficha: busca la mejor fuente en el idioma elegido que quepa en el equipo y la
  baja. Entre fuentes parecidas prefiere las de hasta 10 GB. No descarga Usenet, HLS ni DASH.
- "Descargar solo con WiFi" (pantalla Descargas), activado de fábrica. La descarga espera y sigue sola.
- No se empieza una descarga que no cabe; siempre se dejan 500 MB libres. Si vence un enlace de TorBox u
  otro debrid pedido por la app, se pide uno nuevo y sigue donde iba.
- Reproducción más resistente a cortes: en WiFi se cargan hasta 3 minutos por adelantado (menos en archivos
  muy pesados o equipos con poca memoria), se evita el ahorro de energía del WiFi y se espera a que vuelva la red.
  Si no llegan datos en 25 s se reabre el enlace en el mismo minuto; si no basta, ofrece una fuente más
  liviana. Una fuente elegida a mano que no parte en 20 s se cambia por la siguiente mejor.
- Nombre, ícono, animación de inicio e identificador propios (`com.angelogdz.butaca`).
- Las actualizaciones se buscan en este repositorio.

## Dónde está cada cosa

- Reglas de idioma y calidad: `composeApp/src/commonMain/kotlin/com/nuvio/app/features/streams/StreamLanguage.kt`
- Botones y vista: `StreamLanguageView.kt`, en la misma carpeta
- Elección de la mejor fuente: `StreamBestPick.kt`, en la misma carpeta
- Guía: `LiveTvGuide.kt` y `LiveTvGuideLoader.kt`, en `features/livetv`
- Miniaturas y volumen: `PlayerSeekThumbnails.kt` y `PlayerVolumeBoost.kt`, en `features/player`
- Descargas: `BestDownload.kt`, `DownloadNetworkSettings.kt`, `DownloadSpace.kt` y `DownloadLinkRenewal.kt`, en
  `features/downloads`
- Cortes de conexión: `PlaybackStallMonitor.kt`, `PlayerScreenRuntimeStalls.kt` y `StreamBufferPlan.kt`, en
  `features/player`
- Lo que se sincroniza: `core/sync/ButacaSettingsPayload.kt`
- Ícono y logotipo: `branding/generar.py`
- Compilación: `.github/workflows/butaca.yml`

## Secretos de GitHub Actions

| Nombre | Para qué |
|---|---|
| `BUTACA_KEYSTORE_BASE64`, `BUTACA_KEYSTORE_PASSWORD` | Firma fija, para poder actualizar sin desinstalar |
| `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET` | Conectar Trakt (redirección: `butaca://auth/trakt`) |
| `TMDB_API_KEY` | Clave de TMDB incluida; también se puede poner en los ajustes de la app |
