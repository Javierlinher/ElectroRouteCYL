# ElectroRoute CYL

**ElectroRoute CYL** es una aplicación Android desarrollada en **Kotlin** para la planificación de rutas en vehículo eléctrico dentro de **Castilla y León**.

La aplicación permite gestionar vehículos eléctricos, consultar estaciones de carga reales, calcular rutas, estimar consumo y autonomía, detectar situaciones de batería insuficiente y guardar rutas o lugares favoritos.

---

## Funcionalidades principales

- Registro e inicio de sesión de usuarios mediante Firebase Authentication.
- Inicio de sesión con correo y contraseña.
- Inicio de sesión con Google.
- Gestión de vehículos eléctricos del usuario.
- Añadir vehículos desde catálogo o de forma manual.
- Selección de vehículo activo para los cálculos de ruta.
- Visualización de estaciones de carga reales en el mapa.
- Búsqueda de origen y destino mediante Google Places.
- Cálculo de rutas con Google Routes API.
- Estimación de consumo y autonomía.
- Ajuste del consumo según temperatura y tipo de ruta.
- Aviso de batería insuficiente.
- Búsqueda de estación útil o estación cercana.
- Guardado y consulta de rutas.
- Gestión de lugares favoritos.
- Ajustes de margen de seguridad, conector preferido, potencia de carga e idioma.
- Interfaz disponible en español e inglés.

---

## Capturas de pantalla

> Añadir aquí capturas reales de la aplicación.

| Inicio | Vehículos | Mapa |
|---|---|---|
| ![Inicio](docs/screenshots/home.png) | ![Vehículos](docs/screenshots/vehicles.png) | ![Mapa](docs/screenshots/map.png) |

| Ruta | Favoritos | Ajustes |
|---|---|---|
| ![Ruta](docs/screenshots/route.png) | ![Favoritos](docs/screenshots/favorites.png) | ![Ajustes](docs/screenshots/settings.png) |

---

## Tecnologías utilizadas

### Aplicación Android

- Kotlin
- Android Studio
- XML Layouts
- ViewBinding
- ViewModels
- LiveData
- Coroutines
- Material Components

### Backend y servicios externos

- Firebase Authentication
- Cloud Firestore
- Google Maps SDK for Android
- Google Places SDK
- Google Routes API
- Open-Meteo API

### Tratamiento de datos

- Python
- pandas
- requests
- selenium
- openpyxl

---

## Fuentes de datos

La aplicación trabaja con datos reales preparados previamente mediante scripts de Python.

| Fuente | Uso |
|---|---|
| IDAE | Catálogo de vehículos eléctricos |
| Datos Abiertos Castilla y León | Estaciones de carga |
| Open-Meteo | Temperatura para ajustar el cálculo de consumo |
| Google Routes API | Distancia, duración y trazado de rutas |
| Google Places SDK | Búsqueda de lugares |

Los datos externos fueron procesados y adaptados a formato JSON para su posterior carga en Firebase Cloud Firestore.

---

## Arquitectura

La aplicación sigue una arquitectura sencilla inspirada en **MVVM**, separando la interfaz, la lógica de presentación, el acceso a datos y los modelos.

Estructura general:

```text
app/
 └── src/main/java/com/example/electroroutecyl/
      ├── data/
      │    ├── model/
      │    └── repository/
      ├── ui/
      │    ├── auth/
      │    ├── splash/
      │    ├── home/
      │    ├── vehicles/
      │    ├── map/
      │    ├── favorites/
      │    ├── routes/
      │    └── settings/
      ├── viewmodel/
      └── utils/
```
Principales capas:

Capa	Función
Activities	Controlan los flujos principales de la aplicación
Fragments	Muestran las pantallas y recogen acciones del usuario
ViewModels	Mantienen el estado y coordinan operaciones
Repositories	Acceden a Firebase, APIs externas y datos locales
Models	Representan las entidades principales
Utils	Contienen cálculos y funciones auxiliares
Base de datos

La aplicación utiliza Cloud Firestore como base de datos principal.

Estructura general:

catalogVehicles
 └── {vehicleId}

chargingStations
 └── {stationId}

users
 └── {uid}
      ├── userVehicles
      │    └── {userVehicleId}
      ├── savedPlaces
      │    └── {placeId}
      ├── savedRoutes
      │    └── {routeId}
      └── settings
           └── preferences

Las colecciones catalogVehicles y chargingStations contienen datos globales de la aplicación.
Los vehículos del usuario, rutas guardadas, favoritos y preferencias se almacenan dentro de users/{uid}.

Cálculo de consumo y autonomía

ElectroRoute CYL estima el consumo de una ruta partiendo del consumo medio del vehículo y aplicando factores correctores por temperatura y tipo de ruta.

Fórmula principal:

consumoAjustado = consumoBase × factorTemperatura × factorTipoRuta

Multiplicadores por temperatura:

Temperatura	Multiplicador
< 0 ºC	1.35
0 - 10 ºC	1.18
10 - 20 ºC	1.05
20 - 30 ºC	1.00
> 30 ºC	1.08

Multiplicadores por tipo de ruta:

Tipo de ruta	Multiplicador
Ciudad	0.98
Mixta	1.00
Carretera / autovía	1.18

A partir del consumo ajustado, la aplicación calcula:

energía disponible;
autonomía estimada;
consumo de la ruta;
batería estimada al llegar;
margen de seguridad.

Si la batería estimada al llegar queda por debajo del margen de seguridad, la aplicación muestra un aviso de batería insuficiente y ofrece alternativas al usuario.

Configuración del proyecto

Para ejecutar el proyecto es necesario disponer de un proyecto configurado en Firebase y claves de API de Google Cloud.

1. Clonar el repositorio
git clone https://github.com/usuario/electroroute-cyl.git
2. Abrir en Android Studio

Abrir la carpeta del proyecto desde Android Studio y esperar a que Gradle sincronice las dependencias.

3. Configurar Firebase

Añadir el archivo:

app/google-services.json

Este archivo debe generarse desde Firebase Console para el paquete de la aplicación.

4. Configurar claves de API

Crear o editar el archivo local.properties y añadir:

MAPS_API_KEY=TU_CLAVE_DE_MAPS
PLACES_API_KEY=TU_CLAVE_DE_PLACES
ROUTES_API_KEY=TU_CLAVE_DE_ROUTES

Las claves deben tener activadas las APIs necesarias en Google Cloud:

Maps SDK for Android
Places API
Routes API
Requisitos de desarrollo
Android Studio
Kotlin
Gradle
JDK 21
Firebase
Google Cloud Console

Configuración usada en el proyecto:

Herramienta	Versión
Kotlin	2.2.0
Android Gradle Plugin	8.10.0
Gradle	8.13
JDK	21
compileSdk	36
minSdk	24
targetSdk	36
Instalación de la APK

Si se dispone de la APK generada:

Descargar el archivo .apk.
Abrirlo desde un dispositivo Android.
Permitir la instalación desde fuentes externas si el sistema lo solicita.
Instalar la aplicación.
Abrir ElectroRoute CYL.
Estado del proyecto

Proyecto desarrollado como Trabajo de Fin de Ciclo de Desarrollo de Aplicaciones Multiplataforma.

La aplicación se encuentra en una versión funcional, con las principales características implementadas y probadas en dispositivo físico.

Trabajo futuro

Posibles mejoras futuras:

Añadir información en tiempo real sobre disponibilidad de puntos de carga.
Incorporar filtros avanzados de estaciones.
Mejorar el cálculo de consumo con desnivel, viento, tráfico o velocidad media.
Integrar datos reales del vehículo mediante APIs de fabricantes.
Implementar notificaciones.
Mejorar el sistema offline y la caché.
Añadir estadísticas de uso.
Crear un panel de administración.
Desarrollar pruebas automatizadas.
Ampliar la aplicación a otras comunidades autónomas.
Refactorizar clases extensas como MapFragment para mejorar la mantenibilidad.
Autor

Javier Linares Herrero

Proyecto desarrollado para el ciclo de Desarrollo de Aplicaciones Multiplataforma.

Licencia

Este proyecto se ha desarrollado con fines académicos.
