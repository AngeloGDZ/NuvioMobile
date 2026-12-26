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
- Nombre, ícono, animación de inicio e identificador propios (`com.angelogdz.butaca`).
- Las actualizaciones se buscan en este repositorio.

## Dónde está cada cosa

- Reglas de idioma y calidad: `composeApp/src/commonMain/kotlin/com/nuvio/app/features/streams/StreamLanguage.kt`
- Botones y vista: `StreamLanguageView.kt`, en la misma carpeta
- Ícono y logotipo: `branding/generar.py`
- Compilación: `.github/workflows/butaca.yml`

## Secretos de GitHub Actions

| Nombre | Para qué |
|---|---|
| `BUTACA_KEYSTORE_BASE64`, `BUTACA_KEYSTORE_PASSWORD` | Firma fija, para poder actualizar sin desinstalar |
| `TRAKT_CLIENT_ID`, `TRAKT_CLIENT_SECRET` | Conectar Trakt (redirección: `butaca://auth/trakt`) |
| `TMDB_API_KEY` | Clave de TMDB incluida; también se puede poner en los ajustes de la app |
