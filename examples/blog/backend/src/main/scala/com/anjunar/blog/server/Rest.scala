package com.anjunar.blog.server

import com.anjunar.blog.model.{Linked, ReadOnlyMembers}
import com.anjunar.scalaee.annotation.Priority
import com.anjunar.scalaee.cdi.context.{ApplicationScoped, RequestScoped}
import com.anjunar.scalaee.cdi.inject.{Inject, Produces, Singleton, Typed}
import com.anjunar.scalaee.json.mapper.{BindingMode, InputRules, JsonMapper}
import com.anjunar.scalaee.json.mapper.cdi.JsonMapperCustomizer
import com.anjunar.scalaee.json.mapper.spi.{AccessControl, EntityResolver, ReferenceRequest}
import com.anjunar.scalaee.json.mapper.time.javaTime
import com.anjunar.scalaee.orm.{Database, Root, SessionScopes}
import com.anjunar.scalaee.orm.cdi.CurrentSession
import com.anjunar.scalaee.orm.json.{OrmJson, ResolverPolicy, SessionResolver}
import com.anjunar.scalaee.orm.rs.{OrmRest, OrmUnitOfWork}
import com.anjunar.scalaee.orm.rs.json.{OrmEntityLoader, OrmVersionCheck}
import com.anjunar.scalaee.orm.validation.OrmValidation
import com.anjunar.scalaee.reflection.Reflection
import com.anjunar.scalaee.rs.ApplicationPath
import com.anjunar.scalaee.rs.container.{ContainerRequestContext, ContainerRequestFilter, ContainerResponseContext, RequestCompletion}
import com.anjunar.scalaee.rs.core.{Application, Feature, FeatureContext}
import com.anjunar.scalaee.rs.ext.Provider
import com.anjunar.scalaee.rs.json.mapper.JsonMapperFeature
import com.anjunar.scalaee.validation.ValidatorFactory
import com.anjunar.scalaee.validation.cdi.ValidatorFactoryCustomizer

// #application
/** The REST API under `/service`. */
@ApplicationPath("service")
class ServerApplication extends Application
// #application

/** The mapper of the API: the model's annotated members, `java.time` as ISO text, the ORM's ids and versions, and the
  * links never read from a request.
  */
// #mapper
object BlogJson:
  val inputRules: InputRules = InputRules.strict.copy(notAccepted = false, readOnly = false)

  def configure(builder: JsonMapper.Builder): JsonMapper.Builder =
    OrmJson.configure(
      ReadOnlyMembers.configure(builder.binding(BindingMode.Annotated).javaTime().bind[Linked](_.ignoreOnInput(_.links)))
    )

@Singleton
class BlogJsonCustomizer extends JsonMapperCustomizer:
  override def customize(builder: JsonMapper.Builder): Unit =
    BlogJson.configure(builder)
    ()
// #mapper

// #resolver
/** References in a document are looked up in the request's session; a document never creates a root. */
object BlogResolverPolicy extends ResolverPolicy:
  private val root = Reflection.of[Root]
  override def mayCreate(request: ReferenceRequest): Boolean =
    (request.owner.nonEmpty || request.property.nonEmpty) && !request.actual.isSubclassOf(root)

@Singleton
class JsonProducers:
  /** Who may read and write which member is the model's annotations and the resources' checks, not a policy. */
  @Produces
  @ApplicationScoped
  def access(): AccessControl = AccessControl.permitAll

  @Produces
  @RequestScoped
  @Typed(classOf[EntityResolver])
  def resolver(current: CurrentSession): EntityResolver = new SessionResolver(current.get, BlogResolverPolicy)
// #resolver

/** Validation reads the ORM's properties: an empty reference is absent. */
@Singleton
class BlogValidation extends ValidatorFactoryCustomizer:
  override def customize(builder: ValidatorFactory.Builder): Unit =
    builder.valueAccess(OrmValidation.valueAccess).traversal(OrmValidation.traversal)
    ()

// #feature
/** The JSON mapper in JAX-RS: entities in paths loaded from the request's session, a change checked against the
  * version it was read at (409 for a stale one).
  */
@Provider
class BlogJsonFeature @Inject() (mapper: JsonMapper, current: CurrentSession) extends Feature:
  override def configure(context: FeatureContext): Boolean = JsonMapperFeature(mapper)
    .inputRules(BlogJson.inputRules)
    .loader(OrmEntityLoader.cdi(current))
    .check(OrmVersionCheck())
    .configure(context)
// #feature

// #unit-of-work
/** One unit of work per request: a read-only transaction for GET, a writing one for the other methods, committed
  * before the answer is written.
  */
@Provider
@Priority(OrmRest.Priority)
class RequestUnit @Inject() (database: Database, scopes: SessionScopes) extends ContainerRequestFilter, RequestCompletion:

  private val unit = OrmUnitOfWork(database, _ => scopes.current, OrmRest.modeOf)

  override def filter(requestContext: ContainerRequestContext): Unit = unit.filter(requestContext)

  override def beforeWrite(requestContext: ContainerRequestContext, responseContext: ContainerResponseContext): Unit =
    unit.beforeWrite(requestContext, responseContext)

  override def afterCompletion(requestContext: ContainerRequestContext, failure: Option[Throwable]): Unit =
    unit.afterCompletion(requestContext, failure)
// #unit-of-work
