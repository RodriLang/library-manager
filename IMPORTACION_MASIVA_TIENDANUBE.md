# Anaquel 2.18.1 — Alta masiva desde Tiendanube

## Flujo

1. Abrir **Configuración → Integraciones → Tiendanube → Publicaciones de Tiendanube** con un análisis completado.
2. Filtrar por **Sin catálogo**. Los checks sólo están disponibles para casos NOT_IN_CATALOG sin candidatos ni sugerencias.
3. Seleccionar publicaciones individualmente, toda la página o todas las páginas del análisis. La selección se conserva independientemente de los filtros y la paginación.
4. Elegir el formato de los nombres:
   - **Título - Autor** (predeterminado, estricto) y **Autor - Título**: requieren autor identificable.
   - **Título - Autor (autor opcional)**: interpreta la forma habitual cuando encuentra un autor claro. Si no hay separador o el sufijo es dudoso, conserva el nombre completo como título y no crea autor.
   - **Solo título (nombre completo)**: usa todo el nombre remoto y deja el autor vacío.
   - **Solo título (antes del guion)**: usa únicamente el texto anterior al primer guion separado por espacios (también – y —); si no hay separador, usa el nombre completo. Deja el autor vacío. Los guiones dentro de palabras no son separadores.
5. Pulsar **Revisar selección**. La vista previa utiliza el mismo parser que la creación efectiva, muestra título/autor(s), permite desmarcar errores de interpretación e indica los libros que se crearán sin autor. Los modos estrictos mantienen pendientes los nombres sin autor claro; los tres nuevos modos permiten autores vacíos. Las publicaciones omitidas siguen pendientes para el flujo Resolver.
6. Confirmar **Crear, agregar y vincular**. Se muestra avance, resultado y detalle de errores; cada caso fallido se puede abrir para resolución individual. Se puede detener después de la publicación actual.

Para los 50 nombres de la primera página del análisis de ejemplo, el parser en modo Título - Autor interpretó 46 y dejó 4 pendientes (dos sin separador y dos con Antología Poética). Es una heurística, no una certificación de identidad: revisar la vista previa. Se reconocen guiones con espacios (incluidos – y —), autores múltiples claros y la atribución colectiva explícita AA. VV. No se inventan autores ni se convierten etiquetas de género/editoriales en autores. En la revisión 2.18.1, el modo de autor opcional interpretó esos mismos 50 nombres: 46 con autor y 4 sin autor, ninguno excluido por el formato. Esto no sustituye las comprobaciones de duplicados, disponibilidad ni stock/precio.

## Reglas del backend

* Requiere un análisis completado de la librería actual, caso sin catálogo, sin candidatos ni sugerencias, tienda activa y variante no vinculada ni ignorada.
* Antes de crear, consulta el producto actual de Tiendanube y selecciona exclusivamente la variante del análisis. Si el nombre cambió después de la revisión, el caso queda pendiente.
* Toma **stock físico actual** (incluido 0), precio vigente de la variante, barcode/SKU con el validador ISBN existente, portada principal, descripción como texto y medidas positivas de envío (kg → gramos, cm sin conversión). Stock desconocido/negativo y precio ausente/no positivo requieren confirmación individual.
* Conserva las categorías comerciales cuando pueden recuperarse mediante el mecanismo existente. Editorial, idioma, páginas, fecha u otros datos bibliográficos no estructurados quedan sin informar. Los modos que permiten importar sin autor crean el libro con una colección de autores vacía, sin generar entidades ficticias.
* Recomprueba ISBN, títulos normalizados y posibles coincidencias de catálogo antes de crear. Se usa bloqueo de caso y de título para evitar duplicaciones en altas automáticas concurrentes. ISBN y vínculos conservan las restricciones existentes.
* Reutiliza la creación de libro, inventario NEW, precio con origen TIENDANUBE_IMPORT, movimiento de stock inicial y vínculo LINKED dentro de una sola transacción por publicación. Stock mínimo = 0.
* No envía actualizaciones de stock/precio ni publicaciones a Tiendanube; no encola sincronización de stock. El flujo individual y la vinculación de coincidencias seguras siguen disponibles.

## Decisión de procesamiento

No se agregó un job persistente ni migraciones. El frontend procesa la selección de forma asíncrona y secuencial con una solicitud acotada por caso (timeout de 45 s); continúa ante errores individuales, y se detiene ante fallos de conexión/autorización o disponibilidad remota. Cada caso confirmado por el backend queda guardado, aunque se cierre la pantalla. Las solicitudes que aún no se enviaron no continuarán en segundo plano. En caso de pérdida de respuesta, se vuelve a consultar la selección de pendientes; evitar reintentar a ciegas.

Este diseño limita concurrencia y exposición a timeouts del servidor. Un job persistente sería una evolución si la operación debe sobrevivir al cierre de la pestaña o ejecutarse en lotes de miles.

## API

Bajo `/api/integrations/tiendanube/management/import-analysis-runs`:

* `GET /{runId}/new-book-candidates`: IDs y nombres elegibles de todas las páginas.
* `GET /{runId}/new-book-preview?nameFormat=TITLE_AUTHOR`: título, autores y motivo de exclusión por caso; también admite AUTHOR_TITLE, TITLE_AUTHOR_OPTIONAL, TITLE_ONLY y TITLE_BEFORE_SEPARATOR.
* `POST /{runId}/items/{itemId}/auto-create-book-and-resolve`: cuerpo `{"nameFormat":"TITLE_AUTHOR"}`; una transacción por publicación.

## Instalación y verificación

Los ZIP conservan la estructura y archivos de origen de los adjuntos; incorporar los cambios en los repositorios locales existentes (no eliminar archivos que no estaban en los adjuntos). Desplegar primero backend y luego frontend 2.18.1. Sin Flyway adicional.

Pruebas agregadas:

* Java: `TiendanubeImportAnalysisAutomaticBookDataTest`, `TiendanubeImportAnalysisAutoResolutionTest`.
* Angular: `tiendanube-import-page.spec.ts`.

En un entorno de desarrollo con dependencias instaladas:
```sh
# Backend
mvn -Dtest=TiendanubeImportAnalysisAutomaticBookDataTest,TiendanubeImportAnalysisAutoResolutionTest test
mvn test
# Frontend
npm run build:dev
npm test -- --watch=false --include='**/tiendanube-import-page.spec.ts'
```

En la sesión de edición sólo se pudo compilar y ejecutar el parser Java puro con los 50 nombres facilitados (modo estricto: 46 interpretados, 4 omitidos; autor opcional: 46 con autor, 4 sin autor); los archivos Java se analizaron sintácticamente con el compilador JDK, y los TypeScript modificados pasaron el analizador sintáctico integrado de Node. No estaban disponibles Maven, dependencias Angular ni acceso a sus registries, por lo que no se efectuó un build integral ni se ejecutaron los tests JUnit/Angular ni se realizaron llamadas reales a Tiendanube.

### Prueba funcional recomendada (desarrollo, tienda de prueba)

- Seleccionar dos casos de páginas diferentes y confirmar que ambos se mantienen marcados; después probar la selección de todas las páginas.
- Previsualizar los nombres de ejemplo y verificar que Antología Poética quede excluido en el modo estricto. Probar autor opcional con Entre mi hijo y yo y Lo impensable - Leticia Martin, y las dos opciones de solo título. Comprobar que los casos sin autor muestran Sin autor informado y que se puede desmarcar una interpretación incorrecta. Verificar alineación de botones/combo en escritorio y el apilado móvil.
- Importar 2 o 3 libros, incluyendo un stock 0 y otro stock mayor a 0; comprobar libro, portada, autor(es), dimensiones, precio vigente TIENDANUBE_IMPORT, movimiento de stock y vínculo LINKED.
- Comprobar que no se encolen jobs SYNC_STOCK/SYNC_PRICE ni se modifiquen datos en Tiendanube.
- Repetir la importación del mismo caso: no debe crear duplicados. Crear una coincidencia en catálogo tras el análisis: el caso debe quedar pendiente.
- Simular un fallo de alta individual y confirmar que los demás continúan y que no queda un libro huérfano creado por ese intento. Verificar separación por librería.
- Detener después del caso actual y reintentar los pendientes; verificar resultado y recuentos del análisis.
- Cuando todo funcione, importar el resto de las publicaciones seleccionadas.
