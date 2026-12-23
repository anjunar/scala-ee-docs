# Annotations

Every Scala annotation across the family, grouped by library, with parameters, defaults, and exact semantics. Because
annotations are ordinary Scala classes, pass named constructor arguments directly — e.g. `@Size(max = 20)` leaves every
other parameter at its default. See the individual [guides](../guides/index.md) for usage examples.

## Reflection

Package `com.anjunar.scalaee.reflection.annotation`, module `scala-ee-reflection-api`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@reflect` | | On a class: a root of `reflectionScope := Annotated`, so the class is described. On an annotation class: a framework annotation, whose values a framework reads; the build checks what that needs (R115). |
| `@unreflected` | | Leaves a class, trait, object, enum or member out of the metadata, whatever the scope. |
| `@notInherited` | | On an annotation class: its occurrences show only on the element they are written on, not on subclasses. |
| `@arrays` | | The class's metadata can create arrays of it (`ClassDescriptor.newArray`). |
| `@proxied` | `optional = false`, `delegating = true`, `intercepted = true` | On an annotation class: a class or trait that carries it requests a proxy shape (interceptors, client proxies). |
| `@proxiedResult` | `optional = false` | On an annotation class: requests the proxy shape of the annotated member's result type. |
| `@proxiedParameter` | `optional = false` | On an annotation class: requests the proxy shape of the annotated parameter's type. |
| `@proxiedConstructor` | | Chooses the constructor that a class's proxies call. |

## Annotations shared by the family

Package `com.anjunar.scalaee.annotation`, module `scala-ee-annotation`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@Priority` | `value: Int` | The priority of an alternative, interceptor, decorator, observer or provider. |
| `@PostConstruct` | | The method called after injection, before the instance is used. |
| `@PreDestroy` | | The method called before the instance is destroyed. |

## CDI

Module `scala-ee-cdi-api`; the package is named in each row.

| Annotation | Package | Parameters | What it does |
|---|---|---|---|
| `@Inject` | `cdi.inject` | | A bean constructor (a secondary one; the primary constructor needs none), an injected `var`, or an initializer method. |
| `@Produces` | `cdi.inject` | | A producer method or property. |
| `@Disposes` | `cdi.inject` | | The disposed parameter of a disposer method. |
| `@Named` | `cdi.inject` | `value = ""` | A bean name and qualifier; empty means the default name. |
| `@Default` | `cdi.inject` | | The qualifier of a bean or injection point that declares no other. |
| `@Qualifiers.Any` | `cdi.inject` | | The qualifier every bean has. |
| `@Qualifier` | `cdi.inject` | | On an annotation class: a qualifier. |
| `@Typed` | `cdi.inject` | `value: Class[?]*` | Restricts the bean types to the classes listed, plus `Any` and `AnyRef`. |
| `@Alternative` | `cdi.inject` | | An alternative, selected by `@Priority`. |
| `@Vetoed` | `cdi.inject` | | Excludes a class from discovery. |
| `@Singleton` | `cdi.inject` | | One instance per container, injected without a proxy. |
| `@Scope` | `cdi.inject` | | On an annotation class: a pseudo-scope. |
| `@Stereotype` | `cdi.inject` | | On an annotation class: a stereotype. |
| `@Inherited` | `cdi.inject` | | On a scope, qualifier, stereotype or binding: inherited from superclasses, never from traits. |
| `@TransientReference` | `cdi.inject` | | A dependent instance in a constructor or initializer parameter is destroyed when the call returns. |
| `@Intercepted`, `@Decorated` | `cdi.inject` | | Qualify the `Bean[?]` an interceptor or decorator injects: the bean it serves. |
| `@Dependent` | `cdi.context` | | The default scope: a new instance per injection point. |
| `@ApplicationScoped` | `cdi.context` | | One instance per container, behind a client proxy. |
| `@RequestScoped` | `cdi.context` | | One instance per request, behind a client proxy. |
| `@SessionScoped` | `cdi.context` | | One instance per HTTP session, behind a client proxy. |
| `@NormalScope` | `cdi.context` | | On an annotation class: a normal scope. |
| `@Initialized`, `@BeforeDestroyed`, `@Destroyed` | `cdi.context` | `value: Class[?]` | Qualify the events of a context's life: `@Initialized(classOf[ApplicationScoped])`. |
| `@ActivateRequestContext` | `cdi.context` | | Activates a request context for the intercepted call when none is active. |
| `@Observes` | `cdi.event` | `notifyObserver = Reception.Always`, `during = TransactionPhase.InProgress` | The event parameter of a synchronous observer. |
| `@ObservesAsync` | `cdi.event` | `notifyObserver = Reception.Always` | The event parameter of an asynchronous observer. |
| `@Interceptor` | `cdi.interceptor` | | An interceptor class, enabled by `@Priority`. |
| `@InterceptorBinding` | `cdi.interceptor` | | On an annotation class: an interceptor binding. |
| `@AroundInvoke` | `cdi.interceptor` | | The interceptor's method around business methods: one `InvocationContext` parameter. |
| `@AroundConstruct` | `cdi.interceptor` | | The interceptor's method around construction. |
| `@Nonbinding` | `cdi.interceptor` | | A member of a qualifier or binding that comparisons ignore. |
| `@Decorator` | `cdi.decorator` | | A decorator class, enabled by `@Priority`. |
| `@Delegate` | `cdi.decorator` | | The decorator's delegate: one constructor parameter of a trait type. |
| `@WithAnnotations` | `cdi.spi` | `value: Class[?]*` | Restricts an extension's `ProcessAnnotatedType` observer to types that carry one of the annotations. |

## Validation

Every constraint takes `message` (a key in braces or a text; default `{scalaee.validation.<Name>.message}`) and
`groups` (default none, the `Default` group) besides the parameters listed.

The model, package `com.anjunar.scalaee.validation`, module `scala-ee-validation`:

| Annotation | Parameters | What it does |
|---|---|---|
| `@Constraint` | `validatedBy`, `validatedByClass` | On an annotation class: a constraint, with its validators. |
| `@Valid` | | Cascades into the value: an object, an `Option`'s content, a collection's elements, a map's values. |
| `@ReportAsSingleViolation` | | A composed constraint reports one violation with its own message. |
| `@OverridesAttribute` | `constraint: Class[?]`, `name` | On a composed constraint's parameter: it sets an attribute of a composing constraint. |
| `@GroupSequence` | `value: Array[Class[?]]` | On a group trait: the groups, validated in order until one fails. |

The built-in constraints, package `com.anjunar.scalaee.validation.constraints`, module `scala-ee-validation`. `null`
and `None` pass every constraint except `@NotNull`, `@NotEmpty` and `@NotBlank`, so on an `Option` a constraint means
"if present".

| Constraint | Parameters | Holds when the value |
|---|---|---|
| `@NotNull`, `@Null` | | is present (`Some`, not `null`), or absent |
| `@AssertTrue`, `@AssertFalse` | | is `true`, or `false` |
| `@Min`, `@Max` | `value: Long` | is at least, or at most, `value` |
| `@DecimalMin`, `@DecimalMax` | `value: String`, `inclusive = true` | is above, or below, a decimal |
| `@Positive`, `@PositiveOrZero`, `@Negative`, `@NegativeOrZero` | | has that sign |
| `@Range` | `min = 0`, `max = Long.MaxValue` | lies between `min` and `max` |
| `@Digits` | `integer`, `fraction` | has at most that many digits before and after the point |
| `@Size` | `min = 0`, `max = Int.MaxValue` | has a size in range: a text, a collection, a map, an array |
| `@Length`, `@CodePointLength` | `min = 0`, `max = Int.MaxValue` | has a length in range, in characters or in code points |
| `@NotEmpty`, `@NotBlank` | | is not empty, or contains a character that is not white space |
| `@Pattern` | `regexp`, `flags = Array()` | matches the expression as a whole |
| `@Email` | `regexp = ".*"`, `flags` | is an e-mail address (and matches `regexp`) |
| `@URL` | `protocol`, `host`, `port = -1`, `regexp`, `flags` | is a URL, with that protocol, host or port where set |
| `@UUID` | `allowEmpty = false`, `allowNil = true`, `version`, `variant`, `letterCase` | is a UUID of those versions and variants |
| `@UniqueElements` | | has no element twice |
| `@GreaterThan`, `@LessThan` | `property`, `orEqual = false` | compares so with another property of the object |
| `@EqualTo`, `@NotEqualTo` | `property` | equals, or differs from, another property |
| `@RequiredWhen`, `@NullWhen` | `property`, `in`, `notIn` | is present, or absent, while another property has one of the values |
| `@BothOrNeither` | `property` | is present exactly when another property is |
| `@Satisfies` | `rule: PropertyRule` | meets a rule over the object, written in Scala |
| `@Each` | `constraints: Array[StaticAnnotation]` | has elements (or an `Option`'s content) that meet the constraints; `new Valid()` among them cascades |
| `@EachKey`, `@EachValue` | `constraints` | has map keys, or values, that meet the constraints |

More constraints, module `scala-ee-validation-extras` (package `validation.extras`) and `scala-ee-validation-time`
(package `validation.time`):

| Constraint | Parameters | Holds when the value |
|---|---|---|
| `@LuhnCheck`, `@Mod10Check`, `@Mod11Check` | `startIndex`, `endIndex`, `checkDigitIndex`, `ignoreNonDigitCharacters`, and each algorithm's weights | has a valid check digit |
| `@CreditCardNumber` | `ignoreNonDigitCharacters = false` | passes the Luhn check |
| `@EAN` | `type = EAN13` | is an EAN-13 or EAN-8 |
| `@ISBN` | `type = ISBN_13` | is an ISBN-13, an ISBN-10, or either (`ANY`) |
| `@Past`, `@PastOrPresent`, `@Future`, `@FutureOrPresent` | | is a time before or after now (`java.time` types) |
| `@DurationMin`, `@DurationMax` | `days`, `hours`, `minutes`, `seconds`, `millis`, `nanos`, `inclusive = true` | is a `Duration` at least, or at most, that long |

## JSON Mapper

Package `com.anjunar.scalaee.json.mapper.annotation`, module `scala-ee-json-mapper`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@JsonProperty` | `name = ""` | Binds a member, under its name or `name`; opts a `lazy val` or a parameterless `def` in. Under `BindingMode.Annotated` only these are bound. |
| `@JsonIgnore` | `output = true`, `input = true` | Leaves the member out of output, input, or both. |
| `@JsonId` | | The class's identity, inherited by subclasses. |
| `@JsonAlways` | | No view filters the member out. |
| `@JsonWith` | `codec: JsonCodec[?]` | The member's JSON form is the codec's. |
| `@JsonInline` | | A map with string keys whose entries are fields of the owner's object. |
| `@JsonTypeName` | `name` | The class's name under the type key. |

## Servlet

Package `com.anjunar.scalaee.servlet.annotation`, module `scala-ee-servlet-api`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@WebServlet` | `value`, `urlPatterns`, `name`, `loadOnStartup = -1`, `asyncSupported = false`, `initParams` | Declares a servlet. |
| `@WebFilter` | `value`, `urlPatterns`, `servletNames`, `filterName`, `dispatcherTypes = Request`, `asyncSupported = false`, `initParams` | Declares a filter. |
| `@WebListener` | `value = ""` | Declares a listener. |
| `@WebInitParam` | `name`, `value`, `description = ""` | An initialization parameter of a servlet or filter. |
| `@MultipartConfig` | `location`, `maxFileSize = -1`, `maxRequestSize = -1`, `fileSizeThreshold = 0` | The servlet reads `multipart/form-data`; sizes in bytes, -1 without a limit of its own. |
| `@HandlesTypes` | `value: Class[?]*` | The classes a `ServletContainerInitializer` is given. |
| `@Streaming` | | The servlet needs a blocking, streaming body; a platform that cannot give it refuses the deployment. |

## JAX-RS

Package `com.anjunar.scalaee.rs` (others as named), module `scala-ee-jax-rs-api`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@ApplicationPath` | `value` | The prefix of every resource, on the `Application` subclass. |
| `@Path` | `value` | The path of a resource class or trait, or of a method relative to it. |
| `@GET`, `@POST`, `@PUT`, `@DELETE`, `@PATCH`, `@HEAD`, `@OPTIONS` | | The HTTP method of a resource method. |
| `@HttpMethod` | `value` | On an annotation class: another HTTP method's annotation. |
| `@Produces`, `@Consumes` | `value: String*` | The media types a method produces and consumes. |
| `@PathParam`, `@QueryParam`, `@HeaderParam`, `@FormParam`, `@CookieParam`, `@MatrixParam` | `value = ""` | Binds a parameter to a part of the request. A `@PathParam` of an entity type is loaded by its identity. |
| `@BeanParam` | | A parameter whose class gathers parameters, in its constructor or its `var` members. |
| `@DefaultValue` | `value` | The value of a parameter the request does not have. |
| `@Encoded` | | The parameter's value with its percent escapes. |
| `@NameBinding` | | On an annotation class: filters that carry it apply where a method carries it. |
| `@Context` (`rs.core`) | | A value of the request's context: `UriInfo`, `HttpHeaders`, `SecurityContext`, `Request` and others. |
| `@Provider` (`rs.ext`) | | A provider class: filters, mappers, entity providers, converters, features. |
| `@Suspended` (`rs.container`) | | An `AsyncResponse` parameter: the method answers through it, later. |
| `@PreMatching` (`rs.container`) | | A request filter that runs before matching. |
| `@ReadsEntity` (`rs.container`) | | A request filter that reads the request's body. |
| `@RestClient` (`rs.client`) | `value = ""` | A trait whose methods are calls of a service. |
| `@UseView` (`rs.json.mapper`, module `scala-ee-jax-rs-json-mapper`) | `value: ViewOf[?]` | The JSON view a method's entity, or a parameter, is read and written with. |

## ORM

Package `com.anjunar.scalaee.orm`, module `scala-ee-orm-api`, unless a row says otherwise.

| Annotation | Parameters | What it does |
|---|---|---|
| `@Table` | `name` | The class's table, where it is not the class name in snake case. |
| `@Column` | `name = ""`, `length = 0`, `precision = 0`, `scale = 0` | A member's column: its name and size. |
| `@SchemaId` | `id` | A stable id of a table or column, so that a rename is recognized as one. |
| `@SchemaIds` | `id = ""`, `version = ""` | The stable ids of the inherited `id` and `version` columns. |
| `@Required` | | The member holds a value: a `Ref` that is not empty, an `Option` that is not `None`; `NOT NULL`. |
| `@Unique` | `name = ""`, `members: String*` | A unique key over members (with the tenant, on a tenant's table). |
| `@UniqueAcrossTenants` | `name = ""`, `members: String*` | A unique key over all tenants. |
| `@Index` | `name`, `members: String*` | An index beside the derived ones. |
| `@Generated` | | A column the database fills; read back by the save. |
| `@Embedded` | | A member whose properties are columns of the owner's table, `<member>_<column>`. |
| `@Transient` | | No column: the ORM never reads or writes the member. |
| `@JsonColumn` | | A text member holding a JSON document: `jsonb`. |
| `@Convert` | `converter: ColumnConverter[?, ?]` | Stores the member's type as a column type through a converter. |
| `@Localized` | `fallback = ""`, `indexed = false` | A text with one value per locale, in a `jsonb` column. |
| `@BatchSize` | `size` | How many owners or references one lazy load serves. |
| `@JoinTable` | `name = ""`, `ownerColumn = ""`, `targetColumn = ""` | The link table of a set or list of references. |
| `@OrderColumn` | `name = "position"` | The position column of a list of references. |
| `@OrderBy` | `value` | The order a set loads in: members, each `asc` or `desc`. |
| `@ListIndex` | | An element's index in its owned list, read-only. |
| `@Owner` | | An owned entity's pointer to the entity whose collection holds it. |
| `@References` | `target: Class[?]`, `onDelete = OnDelete.Restrict` | A plain id member with a foreign key to another root's table. |
| `@Discriminator` | `value = ""`, `column = "type"` | Single-table inheritance: the class's value in the type column. |
| `@TenantScoped` | | The aggregate belongs to a tenant. |
| `@Transactional` (`orm.cdi`, module `scala-ee-orm-cdi`) | | A business method runs in a transaction of the request's session. |
| `@RequiresNew`, `@ReadOnly` (`orm.cdi`) | | With `@Transactional`: a new session and transaction, or a read-only one. |
| `@TransactionTimeout` (`orm.cdi`) | `seconds` | With `@Transactional`: the transaction's time-out. |
| `@IsolationLevel` (`orm.cdi`) | `value: Isolation` | With `@Transactional`: the isolation level. |
| `@ConsistentRead` (`orm.rs`, module `scala-ee-orm-rs`) | | Every read of a request sees one snapshot: one read-only transaction. |
| `@UniqueKey` (`orm.validation`, module `scala-ee-orm-validation`) | `constraint` | Names the unique key a database violation reported. |

## WebSocket

Package `com.anjunar.scalaee.websocket`, module `scala-ee-websocket-api`.

| Annotation | Parameters | What it does |
|---|---|---|
| `@ServerEndpoint` | `value`, `configurator = classOf[ServerEndpointConfig.Configurator]` | A server endpoint at a path template; the configurator sees the handshake. |
| `@OnOpen` | | Called once the connection is open. |
| `@OnMessage` | `maxMessageSize = -1` | Called with each whole text message; -1 is the deployment's limit, 64 KiB unless set. |
| `@OnClose` | | Called once when the connection has closed. |
| `@OnError` | | Called when the connection fails. |
| `@PathParam` | `value` | A variable of the path template, as a `String` parameter. |

Property, Security, Mail, Transaction and UI have no annotations of their own.

<!-- pages: written by docsSync -->

---

[← Reference](index.md) · [Contents](../SUMMARY.md) · [Build plug-ins →](build.md)
