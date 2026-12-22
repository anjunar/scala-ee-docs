# Diagnostics

Complete reference for every diagnostic code emitted by Scala EE's build checks and deployment validators (`R`, `C`,
`V`, `ORM`, `WS`, `SE`). Errors fail the build or abort deployment; warnings fail only under each plug-in's strict
mode; infos summarize build output. See [Build plug-ins](build.md) for how each check runs.

| Prefix | Member | Reported by |
|---|---|---|
| R | Reflection | the generator, during `compile` |
| C | CDI | `cdiValidate`, and the container when it starts |
| V | Validation | `validationCheck` |
| ORM | ORM | `ormValidate`, `ormVerify` |
| WS | WebSocket | `WebSocketDeploymentInfo.install`: one `DeploymentException` with every problem |
| SE | Security | `cdiValidate` and the container's start |

## Reflection (R)

| Code | Level | What it means, and what to do |
|---|---|---|
| R101 | warning (info for inline methods) | A constructor or method cannot be called through the metadata; the message gives the reason. |
| R102 | warning (error for an annotation class marked `@reflect`) | An annotation argument outside what the metadata can hold, so no typed instance of the annotation. |
| R103 | info | A Java annotation is skipped. |
| R104 | info | A class is not described; the message gives the reason. |
| R105 | warning | A property is read-only, because its setter cannot be written in generated code. |
| R108 | warning | A private accessor cannot be used, so the class's private members stay undescribed. |
| R109 | warning | A default argument cannot be filled in; the member stays callable with every argument given. |
| R110 | warning | A case class property cannot be updated with `copy`: its type is outside what generated code can name. |
| R111 | error for the module's own classes, warning for others | A class cannot be read; it is left out and the rest is described. |
| R112 | warning | A property is described but cannot be read: a context function type, `erased`, or a `@static` field on Scala.js. |
| R113 | warning | A class is not described: its class literal cannot be written. |
| R114 | info | An experimental or preview class is not described. |
| R115 | error | An annotation class marked `@reflect` that does not extend `StaticAnnotation`, or has a constructor parameter that is not a public `val`. |
| R116 | info (warning for Java classes without TASTy) | A Java class or member outside what is described. |
| R117 | warning | A private or protected member carries a framework annotation, so no framework sees it (a private `@Inject var` stays unset). Make the member public, or add `derives PrivateAccess` to the class. |
| R118 | warning | A class that is not public carries `@reflect` or is a root of the `Annotated` scope; it is not described. Make it public. |
| R120 | warning (error with `reflectionStrict`) | Annotations copied from an ancestor differ from the ancestor on this class path. Rebuild against the same version of the dependency. |
| R121 | warning | A dependency's build manifest cannot be read; its classes count as undescribed. |
| R122 | info | Classes left out by the scope or the globs, and members left out by `@unreflected`. |
| R123 | info | A class is not adopted, because its own module describes it. |
| R130 | warning (info when optional) | A class requests a proxy and gets none: no proxyable trait, and no class proxy. The message names the reasons. |
| R131 | warning | A trait of a requested shape is not proxyable; a `val` in it is the usual reason: declare it as `def`. |
| R132 | warning | The traits of one shape declare members that no class can implement together. |
| R133 | warning | An annotation that requests interception is on a method no trait of the shape declares: it is not intercepted. |
| R135 | warning | An entry of `reflectionProxyShapes` names nothing on the class path. |
| R136 | warning (info when optional) | A member asks for a proxy of its result type, and the type has none. |
| R137 | warning (info when optional) | A parameter asks for a proxy of its type, and the type has none. |
| R138 | info | A class without a trait shape gets no delegating class proxy; the message names the statements or members, and suggests `@proxiedConstructor` where the constructor is the cause. |
| R139 | info | A class without a trait shape gets no intercepted subclass: abstract, final, or no usable constructor. |
| R150 | info | A method calls through `this` a member that only a delegating proxy intercepts, so that call is not intercepted. |
| R151 | info | A proxied type declares `Serializable`; the proxies are not serializable. |
| R152 | info | A Java interface is adopted from its class file. |
| R153 | warning | A literal name in `reflectionAdopt` matches no class. |

## CDI (C)

C1xx are problems of a bean's definition, C2xx of the deployment (checked where `cdiApplication := true`), C3xx are
warnings about Scala's differences from Java.

| Code | Level | What it means, and what to do |
|---|---|---|
| C101 | error | Two `@Inject` constructors. |
| C102 | error | A producer's result type contains a wildcard. |
| C103 | error | `@Inject` on a `val` or a `def`; inject a `var`, a constructor or an initializer. |
| C104 | error | A type variable in the result type of a producer that is not `@Dependent`. |
| C105 | error | A malformed disposer method. |
| C106 | error | A disposer method without a producer. |
| C107 | error | Conflicting scopes, declared or from stereotypes. |
| C108 | error | An `object` with a scope other than `@Singleton`. |
| C109 | error | `InjectionPoint` injected into a bean that is not `@Dependent`. |
| C110 | error | A by-name parameter as injection point. |
| C111 | error | A member that generated code cannot call, with Reflection's reason. |
| C112 | error | A malformed or repeated lifecycle callback. |
| C113 | error | A malformed observer method. |
| C114 | error | A conditional observer on a `@Dependent` bean. |
| C115 | error | No described constructor; a private one needs `derives PrivateAccess`. |
| C116 | error | Injection or lifecycle callbacks on an `object`. |
| C117 | error | A generic class that is not `@Dependent`. |
| C118 | error | A producer that is also an initializer, disposer or observer. |
| C120 | error | `Instance`, `Provider` or `Event` without a type argument. |
| C121 | error | `@Named` without a value outside an injected field. |
| C122 | error | Two disposer methods for one producer. |
| C123 | error | A malformed initializer method. |
| C124 | error | `@Typed` names a class that is no bean type. |
| C125 | error | An interceptor binding that no interception reaches: on a final, non-public or abstract member, on a member no trait declares when the class is intercepted through its traits, on an object's method, or on a class Reflection has no proxy for. |
| C126 | error | An interceptor method without exactly one `InvocationContext` parameter. |
| C127 | error | An interceptor without a binding, with two methods of one kind, or with producers or observers. |
| C128 | error | Bean metadata injected where it may not be, or with another type argument. |
| C129 | error | A producer whose result class has no type information, and whose bean types `@Typed` does not restrict. |
| C130 | error | An injection point whose type is a type variable. |
| C131 | error | A malformed decorator: abstract, an object, not `@Dependent`, without exactly one `@Delegate` constructor parameter, or with a delegate type that is no trait or has no proxy shape. |
| C132 | error | An `InterceptionFactory` injection point outside a producer method, or with a type argument that is no class or trait. |
| C133 | error | An asynchronous observer made transactional. |
| C134 | error | A member with a CDI annotation that Reflection does not describe (from R117): private or protected without `derives PrivateAccess`, or in an object or trait. |
| C135 | error | A class whose description names a class missing from the class path; it is no bean. |
| C191 | error | An extension that cannot be instantiated or is not described. |
| C192 | error | A malformed lifecycle observer, or one that threw. |
| C199 | error | A problem an extension added, or a malformed change it made. |
| C201 | error | An unsatisfied dependency: no bean has the injection point's type and qualifiers. The message names the injection point. |
| C202 | error | An ambiguous dependency: more than one bean fits. Add a qualifier, `@Typed`, or select an alternative. |
| C203 | error | A cycle of beans that need each other's instance; a normal-scoped bean in the cycle breaks it. |
| C204 | error | Not decidable: Reflection cannot compare the types (a refinement or match type, a class without type information). |
| C205 | error | An unproxyable injection point: the client proxy of the normal-scoped bean cannot be of its type. Inject a trait the bean implements. |
| C206 | error | A decorated bean that Reflection has no proxy for, or a decorated method that is final. |
| C207 | error | `InterceptionFactory[T]` where no registered proxy implements `T`. |
| C208 | error | An invoker that cannot call its target. |
| C209 | error | More than one `TransactionServices` bean where an observer is transactional. |
| C299 | error | A deployment problem an extension added (Security's SE101 among them). |
| C301 | warning | A CDI annotation on a trait, which CDI does not inherit; a JAX-RS contract trait with `@Path` shows it too, up to 1.1. |
| C302 | warning | A class that would be a bean only through a trait's annotation. |
| C303 | warning | An `object` bound to an `@AroundInvoke` interceptor: the JVM constructs objects, so only the container's own calls are intercepted. |
| C304 | warning | A decorator that matches an `object`, which is not decorated. |

## Validation (V)

| Code | Level | What it means, and what to do |
|---|---|---|
| V101 | error | A malformed constraint class: no `@Constraint`, no `@reflect`, no `message` or `groups`, or not a `StaticAnnotation`. |
| V102 | error | A constraint on a class; class-level constraints are not supported. Use a cross-property constraint or `@Satisfies`. |
| V103 | error | A constraint on a method with parameters or on a parameter; method validation is not supported. |
| V104 | error | No validator of the constraint accepts the property's type. |
| V105 | error | A cross-property constraint names a property the class does not have. |
| V106 | error | A cross-property constraint's types do not fit. |
| V107 | error | A cyclic group sequence, or a member of it that is no group. |
| V108 | error | A composed constraint that contains itself. |
| V109 | error | An invalid attribute value: `min > max`, a malformed decimal, a negative `@Digits`. |
| V110 | error | A pattern that does not compile. |
| V111 | error (hint without a Scala.js target) | A pattern that needs ES2018 in a module that links for an older ECMAScript version. |
| V112 | error | A constraint on a type argument (`List[String @NotBlank]`); write `@Each(Array(new NotBlank()))`. |
| V113 | error | `@OverridesAttribute` names an attribute or constraint that does not exist. |
| V114 | error | A constraint on a property that cannot be read. |
| V201 | error | A class with constraints, or the type of a `@Valid` property, is not described. Give it `@reflect`, or widen the scope. |
| V202 | warning | `@Valid` on a type that cannot cascade (text, numbers, enums). |
| V203 | info | A constraint on a `def`: it is validated, unlike with Hibernate Validator. |
| V204 | warning | The same constraint twice on one property with the same groups. |
| V205 | warning | A cross-property constraint that depends on its own property. |
| V206 | warning | Both syntaxes for container elements on one property. |
| V207 | warning | A message key without a message in the default locale. |
| V301 | info | A summary: classes, constraints, cross-property constraints, dependencies. |

## ORM

| Code | Level | What it means, and what to do |
|---|---|---|
| ORM001 | error | A mapping error; the message names the class and the member. |
| ORM002 | — | A reference to a class that is no root; a compile error, since `Ref[T <: Root]`. |
| ORM003 | error | `@BatchSize` below 1. |
| ORM004 | error | A persistent member that is not a stable `val`. |
| ORM005 | error | The schema cannot be derived. |
| ORM006 | error | A statement cannot be rendered. |
| ORM007 | error | An `@Owner` member the mapping refuses: on a root, on a `Ref`, or of the wrong class. |
| ORM008 | error | `@Localized` on a member that is not stored as text. |
| ORM009 | error | An ORM annotation without an instance: the build's Reflection is older than 1.1. Raise the Reflection version. |
| ORM101 | error | A statement the database refuses (`ormVerify`). |
| ORM102 | error | The database's schema differs from the mapping (`ormVerify`). |

## WebSocket (WS)

| Code | What it means, and what to do |
|---|---|
| WS101 | No `@ServerEndpoint`, or its path is not a valid template. |
| WS102 | One of `@OnOpen`, `@OnMessage`, `@OnClose`, `@OnError` on more than one method. |
| WS103 | A parameter that cannot be bound: a `@PathParam` that is not a `String` or names no variable of the path, or a value taken twice. |
| WS104 | `@OnMessage` without exactly one `String` message, or `@OnError` without a `Throwable`. |
| WS105 | A callback that Reflection generated no dispatcher for. |
| WS106 | Two endpoints with the same template. |
| WS107 | A configurator class that is not described; under `reflectionScope := Annotated` it needs `@reflect`. |

All are errors: the deployment does not start.

## Security (SE)

| Code | What it means, and what to do |
|---|---|
| SE101 | More than one bean of type `HttpAuthenticationMechanism`; the message names their classes. Keep one, and let it delegate. |

<!-- pages: written by docsSync -->

---

[← Build plug-ins](build.md) · [Contents](../SUMMARY.md) · [Modules →](modules.md)
