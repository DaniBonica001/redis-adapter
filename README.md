# Redis Adapter (Reactive Cache-Asides and Read‑Through)

Este proyecto es un módulo Java que implementa un **adaptador de Redis** orientado a la arquitectura Hexagonal.  Proporciona patrones de caching reactivos **cache‑aside** y **read‑through** para almacenar información temporal (por ejemplo, tokens de autenticación) sin exponer un microservicio completo.  El propósito es encapsular toda la interacción con Redis y la base de datos detrás de un puerto (`CacheGateway`) y exponerlo como una dependencia reutilizable.

## Estructura del proyecto

El proyecto sigue una estructura en capas:

```   
 src/
 └─ main/
    ├─ java/
    │   └─ com/pragma/redis/
    │      ├─ domain/    → entidades de dominio y puertos
    │      │    ├── model/ → objetos de dominio
    │      │    │    ├── DomainObject.java -→ entidad de dominio
    │      │    │    └── ports
    │      │    │         ├── CacheGateway.java
    │      │    │         └── DatabasePort.java
    │      │    └── usecase/ -> Implementación de casos de uso
    │      │         ├── CacheAside.java
    │      │         └── ReadThrough.java
    │      └── drivenadapter/ → implementación de Redis (adaptador)
    │           ├─ ReactiveRedisTemplateAdapter.java
    │           ├─ dto/
    │           │    └─ CachedInfo.java
    │           ├─ mapper/
    │           │    └─ CacheMapper.java
    │           ├─ util/
    │           │    └─ Constant.java
    │           └─ helper/
    │                └─ ReactiveTemplateAdapterOperations.java
    └─ resources/
       └─ application.yml → configuración de Redis y propiedades del adaptador

```


Además hay un directorio `src/test` con clases de pruebas generadas por Spring Boot.  Si deseas un módulo sin microservicio ni tests de arranque, estos archivos pueden eliminarse.

### Dominio

#### `DomainObject`
Registro de Lombok que representa el objeto de dominio que se quiere almacenar en la caché.  Contiene dos campos:

* `expiresIn`: cadena con la duración del token en segundos.
* `expirationTime`: instante en que expira el valor.

El uso de Lombok (anotación `@Builder`) genera el constructor y un método `toBuilder` para clonar y modificar la instancia.

#### Puertos (`ports`)
Las interfaces definen la comunicación entre el dominio y las capas externas:

- `CacheGateway`: expone los métodos que permiten guardar y recuperar un `DomainObject` de la caché.  Define tres operaciones:
    - `saveInfo(DomainObject, String)` para almacenar un valor en Redis.
    - `getCacheAside(String)` para aplicar el patrón cache‑aside.
    - `getReadThrough(String)` para aplicar el patrón read‑through.
- `DatabasePort`: representa el puerto hacia la base de datos.  Proporciona un único método `get(String)` que retorna un `Mono<DomainObject>` desde la base de datos.  Debe ser implementado por la capa de infraestructura real.

### Casos de uso (`usecase`)

Los casos de uso encapsulan la lógica de negocio y utilizan los puertos del dominio:

#### `CacheAside`

Implementa el patrón **cache‑aside**.  Al solicitar un valor (`getCachedInfo`), primero se consulta la caché (`cacheGateway.getCacheAside(key)`); si el valor existe pero está cerca de expirar, o si no existe, se obtiene de la base de datos (`databasePort.get(key)`), se actualiza la caché y se devuelve.  También contiene un método `shouldRefreshToken` que decide refrescar el dato cuando faltan menos de cinco minutos para su expiración.  Utiliza `boundedElastic()` para ejecutar operaciones de E/S de forma no bloqueante.

#### `ReadThrough`

Este caso de uso representa el patrón **read‑through**: sólo sabe llamar a `cacheGateway.getReadThrough(key)` y delega en la capa de caché la responsabilidad de resolver misses y actualizar Redis.  La clase no conoce la base de datos; en read‑through, la caché actúa como intermediaria y se encarga de consultar la base en caso de fallo:contentReference[oaicite:0]{index=0}.

### Adaptador (`drivenadapter`)

La carpeta `drivenadapter` contiene la implementación de Redis y varios utilitarios:

#### `ReactiveTemplateAdapterOperations<E,K,V>`

Clase abstracta genérica que se apoya en `ReactiveRedisTemplate` de Spring para serializar/deserializar objetos y ejecuta operaciones CRUD básicas.  Configura un `ReactiveRedisTemplate` con serializador JSON (`Jackson2JsonRedisSerializer`) y define métodos para guardar (`save`) y obtener (`findById`) elementos de Redis.  Se parametriza con tres tipos:

- `E`: la entidad de dominio a guardar.
- `K`: tipo de la clave (por ejemplo `String`).
- `V`: clase serializada que se almacenará en Redis.

#### `CachedInfo`

Registro que actúa como DTO para serializar en Redis.  Contiene las mismas propiedades que `DomainObject` (`expiresIn` y `expirationTime`) pero se usa de forma separada para desacoplar la entidad de dominio del formato persistido.

#### `CacheMapper`

Interfaz de MapStruct que transforma entre `DomainObject` y `CachedInfo`.  Define funciones personalizadas para:

- `mapLongToInstant`: convierte un valor epoch (milisegundos desde el 1/1/1970) en `Instant`.
- `mapExpirationTime`: calcula la fecha de expiración sumando `expiresIn` a la hora actual.  Esto se usa al convertir de `DomainObject` a `CachedInfo`.

MapStruct genera la implementación en tiempo de compilación mediante el procesador de anotaciones.

#### `Constant`

Clase utilitaria que centraliza mensajes de log para operaciones de la caché: al guardar, consultar, éxito y error.  Facilita la reutilización de cadenas y mantiene los mensajes consistentes.

#### `ReactiveRedisTemplateAdapter`

Clase que implementa `CacheGateway` y hereda de `ReactiveTemplateAdapterOperations`.  Esta es la pieza clave que integra el acceso a Redis y a la base de datos.  Sus responsabilidades incluyen:

1. **Configuración**: se inyecta un `ReactiveRedisConnectionFactory`, un `ObjectMapper` de `org.reactivecommons.utils` para mapear objetos, una duración de expiración (`defaultExpirationTime`) y una bandera `enableCache` que permite activar/desactivar la caché.  También inyecta el `DatabasePort` para soportar el patrón read‑through.
2. **Guardar datos**: el método `saveInfo` delega en un método privado `save` que utiliza la operación `save(key, entity, expiration)` heredada.  Se registran logs en las distintas etapas mediante los mensajes de `Constant`.
3. **Cache‑aside**: `getCacheAside` simplemente consulta Redis a través de `get(key)` (heredado y adaptado) si la caché está habilitada; si no, devuelve `Mono.empty()`.
4. **Read‑through**: `getReadThrough` realiza la consulta en Redis (`get(key)`); si no encuentra el dato (`switchIfEmpty`), utiliza `Mono.defer(() -> databasePort.get(key))` para posponer la consulta a la base hasta que sea necesario, guarda el valor en la caché (`save(value, key)`) y lo devuelve.  Si la caché está deshabilitada, delega directamente en la base de datos, como recomiendan las implementaciones read‑through:contentReference[oaicite:1]{index=1}.

### Configuración (`application.yml`)

El fichero `src/main/resources/application.yml` define parámetros para Spring Boot y la conexión a Redis:

- `spring.data.redis.host`, `port`, `database`, `connect-timeout`, `timeout` y `ssl.enabled` se leen de variables de entorno con valores por defecto.  Permiten conectar con un clúster de Redis externo.
- `adapter.redis.expiration-time` y `adapter.redis.enabled` configuran el tiempo de vida de los elementos en la caché (en milisegundos) y habilitan o deshabilitan la caché.

### Clase de arranque

`RedisApplication.java` contiene una anotación `@SpringBootApplication` y el método `main` que inicializa un microservicio de Spring Boot.  Si este proyecto se utiliza únicamente como módulo de biblioteca (sin exponer endpoints HTTP), puedes eliminar este archivo y su test asociado `RedisApplicationTests.java`.  La eliminación implica también quitar la dependencia `spring-boot-starter-test` y el bloque de test del `build.gradle` si ya no ejecutarás pruebas de integración.
