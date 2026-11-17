# SportsTech MVP Android — sistema inteligente de asistencia al entrenamiento físico

**Versión:** 1.0 de demostración académica (código fuente Android Kotlin, cámara en vivo).  
**Ejercicio:** sentadilla de perfil.  
**Compatibilidad prevista:** Android 8.0+ (API 26); requiere cámara y una CPU compatible con MediaPipe.  
**Estado:** motor de movimiento compilado/probado localmente con Kotlin; **la aplicación Android completa no ha sido compilada ni probada en teléfono por el autor de este paquete** (entorno sin Android SDK ni internet para descargar dependencias). Incluye compilación automática de APK en GitHub Actions y guía de Android Studio. El funcionamiento final debe verificarse en tu móvil.

## 1. Qué incluye y qué no

Implementado en el código:

- Previsualización de cámara trasera y frontal, con cambio entre ambas.
- Detección de 33 landmarks por **MediaPipe Pose Landmarker Lite** y superposición del esqueleto.
- Ángulo de rodilla **aproximado en 2D**, calculado sobre cadera–rodilla–tobillo del lado seleccionado (`Auto`, `Izquierdo`, `Derecho`).
- Conteo de sentadillas con histéresis (de pie → umbral inferior → de pie) y suavizado; 155° / 110° **son umbrales experimentales, NO recomendaciones médicas**.
- Meta de repeticiones configurable, feedback visual y porcentaje de fotogramas útiles.
- Media de amplitud angular, ángulo mínimo medio, consistencia de amplitudes y FPS inferidos.
- Histórico por participante guardado en SQLite local (sin servidor ni cuenta).
- Registro opcional de conteo manual y ángulo de referencia para calcular error absoluto experimental.
- Motor de decisiones heurístico igual al MVP de PC: datos insuficientes, reducir exigencia, mantener, progresión gradual.
- Exportación de **todas las sesiones** en CSV para analizar resultados del trabajo final.
- 7 pruebas unitarias Kotlin del motor matemático y de reglas, invocadas en CI.

**No incluye:** evaluación médica, detección de lesiones, corrección biomecánica validada, detección multi-persona, seguimiento remoto, sincronización automática con la app de PC, reconocimiento de múltiples ejercicios, medición clínica de ángulos. Las sugerencias NO autorizan aumentar cargas ni entrenar con dolor.

## 2. Cómo obtener un APK con GitHub Actions (recomendado: SIN Android Studio)

El archivo ZIP entregado contiene **código fuente**, no un APK precompilado. Necesitas generar `app-debug.apk` una vez.

1. Crea una cuenta gratuita en https://github.com/ si aún no tienes una.
2. Crea un repositorio **privado** nuevo, por ejemplo `sportstech-android-mvp`; no marques *Add README* al crearlo.
3. Descomprime este ZIP en tu PC, abre una terminal/CMD en la carpeta que contiene `settings.gradle.kts` y `.github`, e inicia un repositorio Git:

   ```bat
   git init
   git add .
   git commit -m "SportsTech MVP Android"
   git branch -M main
   git remote add origin https://github.com/TU-USUARIO/sportstech-android-mvp.git
   git push -u origin main
   ```

   Cambia `TU-USUARIO` por tu usuario de GitHub. Puede pedir autenticación. Si no tienes Git, instala **Git for Windows** desde https://git-scm.com/ o usa GitHub Desktop para publicar la carpeta.
4. En tu repositorio abre la pestaña **Actions**. Si GitHub pregunta si confías en los workflows del repositorio, revísalos y actívalos.
5. Abre **Compilar APK SportsTech Android** → **Run workflow** → **Run workflow**. Si el push activó una ejecución automática, también puedes abrirla.
6. Al terminar correctamente, abre esa ejecución y baja hasta **Artifacts**. Descarga **`SportsTech-Android-APK`**.
7. Descomprime ese artifact: dentro encontrarás **`app-debug.apk`**.
8. Copia el APK a tu Android por cable, Drive o un canal que conserve el archivo íntegro. Abre el archivo en Android y autoriza a la aplicación instaladora elegida (p. ej. Archivos) a **instalar apps desconocidas** cuando Android lo solicite. Instala solamente el APK generado por tu propio repositorio; no es necesario desactivar controles de seguridad globales.
9. Abre **SportsTech MVP** y concede permiso de cámara. **El APK funciona sin conexión después de la instalación**; solo se necesita internet para compilarlo.

Si la compilación falla, entra al job `apk` y abre el paso que aparece en rojo: su salida mostrará el error (descargas bloqueadas, licencias/SDK, dependencia, compilador, etc.). No se ha verificado aún esta compilación completa en GitHub Actions.

> **Firma:** `app-debug.apk` está firmado automáticamente con una **clave de depuración** del entorno de compilación. Sirve para instalar en equipos de prueba, pero no es un APK de publicación para Google Play. Distintas ejecuciones en máquinas diferentes pueden generar firmas debug distintas; si falla una actualización sobre una instalación anterior, guarda/exporta primero los datos y desinstala la anterior. **Desinstalar borra la base de datos local.**

## 3. Alternativa: crear APK con Android Studio en Windows

1. Instala **Android Studio** desde https://developer.android.com/studio.
2. En SDK Manager, instala **Android SDK Platform 35** y **Build Tools 35.0.0**. Verifica que Java 17 sea el JDK de Gradle (Android Studio puede utilizar su JDK integrado).
3. Descomprime este ZIP y usa **Open** en Android Studio, seleccionando la carpeta que contiene `settings.gradle.kts`. Si tu edición de Android Studio requiere un wrapper de Gradle, usa el script de la sección siguiente o genera el wrapper con Gradle 8.9 (`gradle wrapper --gradle-version 8.9`).
4. Deja que sincronice Gradle y descargue dependencias. La tarea `downloadPoseModel` descarga el archivo oficial `pose_landmarker_lite.task` (~5–6 MB) y lo incorpora en el APK.
5. Ejecuta las pruebas con **Gradle** (`:app:testDebugUnitTest`) y compila desde **Build → Build Bundle(s) / APK(s) → Build APK(s)** (el nombre de menú puede variar).
6. El resultado está en `app/build/outputs/apk/debug/app-debug.apk`.

### Compilación desde Windows sin interfaz de Android Studio

Una vez instalado SDK/JDK de Android Studio, haz doble clic en `scripts/compilar_apk_windows.bat`. El script descarga Gradle 8.9, ejecuta las pruebas y construye el APK. Requiere internet y que Java 17 y Android SDK 35 estén disponibles. Cuando termina muestra la ruta del APK.

La carpeta **no incluye gradle-wrapper.jar** porque este paquete se construyó sin acceso a las descargas de Gradle. El workflow de GitHub instala Gradle sin ese archivo.

## 4. Probar el APK en tu teléfono

1. Coloca el móvil fijo, apoyado en un trípode o soporte; deja suficiente distancia para ver **hombro, cadera, rodilla, tobillo y pies**. Una vista lateral real suele funcionar mejor.
2. Si entrenas solo, usa **Cámara: frontal** (verás la pantalla) o trasera si te ayuda a encuadrar mejor. La cámara trasera es la predeterminada.
3. Comprueba que aparece el esqueleto verde y que el ángulo de rodilla muestra un número en vez de `--`. Revisa iluminación, ropa y encuadre si no aparece.
4. Escribe el identificador, por ejemplo `Participante 01`. Meta `6`. Lado anatómico `Auto` (puedes escoger izquierdo/derecho si se pierde el seguimiento).
5. Pulsa **INICIAR**. Permanece de pie un instante, baja solo hasta donde sea cómodo y regresa a posición de pie. Una repetición **solo se registra al completar el ciclo**.
6. Opcionalmente, antes de finalizar, escribe el **conteo manual real** y el ángulo mínimo medido de forma independiente en campos de validación. Si no dispones de goniómetro u otro método de referencia comparable, deja el ángulo vacío.
7. Pulsa **FINALIZAR**: la app guarda la sesión, calcula métricas y ofrece la regla orientativa. Repite con el **mismo participante** para comparar con su última sesión.
8. Pulsa **Historial** para revisar sesiones del participante escrito. Si borras el nombre de participante, verás todas las sesiones.
9. Pulsa **Exportar CSV**, selecciona la carpeta de destino y utiliza el archivo para el capítulo de evaluación del proyecto.

**Recomendación para las primeras pruebas:** haz series de 3 a 6 repeticiones lentas, siempre en rangos cómodos y sin dolor, y compara el conteo automático con el manual. Los umbrales no funcionan para todas las personas ni todas las cámaras; anota las falsas detecciones y evita presentar los resultados como exactos sin validación.

## 5. Problemas habituales

| Situación | Qué revisar |
|---|---|
| Se ve negro / no aparece cámara | Permiso de cámara Android, ninguna otra app usando la cámara, reiniciar app |
| Se ve video pero no puntos | Cuerpo entero de perfil, suficiente luz, aumentar distancia, cambiar lado en Auto/Izquierdo/Derecho |
| No cuenta | Empezar de pie 2+ fotogramas; alcanzar umbrales de prueba y volver a extensión; sin forzar amplitud |
| Conteo con repeticiones omitidas | Oclusión de articulaciones, FPS insuficientes, móvil moviéndose, ropa holgada, rotación corporal |
| APK no se instala | Android 8.0+, permiso de instalación desde esa fuente, arquitectura del dispositivo, firma diferente a otra versión |
| Error de compilación por modelo | Internet durante build y acceso a storage.googleapis.com |
| La app abre pero falla MediaPipe | Ver salida de Logcat: modelo en `src/main/assets`, compatibilidad ABI, tamaño correcto del `.task` |

## 6. Estructura del proyecto

```text
SportsTech_Android_MVP/
├── .github/workflows/build-apk.yml        # Construye y entrega app-debug.apk
├── app/build.gradle.kts                   # Android, MediaPipe y modelo
├── app/src/main/AndroidManifest.xml       # Permiso cámara, actividad
├── app/src/main/res/layout/activity_main.xml
├── app/src/main/java/com/sportstech/mvp/
│   ├── MainActivity.kt                    # Cámara, interfaz, estados, exportación
│   ├── SquatEngine.kt                     # Geometría, conteo, métricas, recomendaciones
│   ├── PoseOverlay.kt                     # Esqueleto sobre video
│   └── SessionStore.kt                    # SQLite, historial y CSV
├── app/src/test/java/com/sportstech/mvp/
│   └── SquatEngineTest.kt                 # Pruebas unitarias
├── scripts/compilar_apk_windows.bat
├── scripts/compilar_apk_windows.ps1
├── ARQUITECTURA_Y_VALIDACION.md
└── README.md
```

## 7. Privacidad, seguridad y alcance

- Solicita **solo** permiso de cámara. No contiene permiso de internet ni recibe videos desde servidores; el modelo está empaquetado en el APK.
- Los registros permanecen en SQLite privado dentro de la aplicación. La exportación CSV crea un archivo solo cuando eliges dónde guardarlo. Trata nombres, datos de actividad y referencias angulares como información potencialmente sensible y solicita consentimiento explícito para las pruebas.
- No guardar fotos/videos no elimina la necesidad de consentimiento si en la investigación se observan o registran participantes. Evita recolectar información sanitaria innecesaria.
- Esta versión es de investigación, **no diagnostica ni trata lesiones** y sus reglas no equivalen a coaching clínico.
- El archivo CSV exporta todas las sesiones locales: cuidado al compartirlo con terceros.
