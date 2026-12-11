package com.anjunar.blog.frontend

import com.anjunar.blog.model.{Account, BlogPost, BlogTag, Page}
import com.anjunar.blog.rest.CatalogSearch
import com.anjunar.scalaee.orm.Ref
import com.anjunar.scalaee.ui.router.{Route, RouteFailure, RouterConfig}
import com.anjunar.scalaee.rs.WebApplicationException
import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}
import scala.util.Try
import scala.util.control.NonFatal

/** What the editors choose from: the authors and the tags, a page of each. */
final case class CatalogData(authors: Page[Account], tags: Page[BlogTag])

/** The blog's pages by path. Every loader calls the REST traits through `api`; the public ones through `initial`, so
  * that the browser hydrates from what the server rendered.
  */
final class BlogRoutes(api: BlogApi, initial: InitialPageData, actions: BlogActions)(using ExecutionContext):

  /** A stand-in that names a post in a path: the server loads it by its id. */
  private def postNamed(id: String): BlogPost =
    val parsed = Try(UUID.fromString(id)).filter(_.toString == id.toLowerCase).getOrElse(throw new HttpFailure(404))
    val post   = new BlogPost
    post.id.set(parsed)
    post

  private def catalog(): Future[Option[CatalogData]] =
    api.session().flatMap { state =>
      if state.link("authors").isEmpty || state.link("tags").isEmpty then Future.successful(None)
      else
        api.authors(_.list(CatalogSearch())).zip(api.tags(_.list(CatalogSearch())))
          .map((authors, tags) => Some(CatalogData(authors, tags)))
    }

  val routes: Seq[Route] = Seq("register", "confirm", "forgot-password", "reset-password").map { endpoint =>
    Route.view(s"/$endpoint") { _ =>
      Future.successful(new RecoveryPage(endpoint, AccountLink.takeToken(), api))
    }
  } ++ Seq(
    Route.view("/account") { _ =>
      api.session()
        .map(state => new AccountPage(Some(state), api, () => actions.retry()))
        .recover { case NonFatal(_) => new AccountPage(None, api, () => actions.retry()) }
    },
    Route.view("/editorial") { context =>
      val search = PostSearch.parse(context.queryParams.get, editorial = true)
      api.editorial(_.list(search.wire())).map(new EditorialListPage(_, search))
    },
    Route.view("/editorial/relationships") { _ =>
      catalog().map(value => new RelationshipPage(value.getOrElse(throw new HttpFailure(403)), api))
    },
    Route.view("/editorial/new") { _ =>
      api.session().zip(catalog()).map { (state, options) =>
        if state.link("editorial").isEmpty then throw new HttpFailure(if state.account.isEmpty then 401 else 403)
        val post = new BlogPost
        state.account.foreach(account => post.author.set(Ref.of(account)))
        new PostEditorPage(post, api, options)
      }
    },
    Route.view("/editorial/posts/:id/translations/de") { context =>
      val named = postNamed(context.pathParams("id"))
      api.editorial(_.read(named)).flatMap { post =>
        if post.link("translation").isEmpty then throw new HttpFailure(403)
        api.translations(_.read(post)).map(new TranslationEditorPage(post, _, api))
      }
    },
    // #edit-route
    Route.view("/editorial/posts/:id/edit") { context =>
      val named = postNamed(context.pathParams("id"))
      api.editorial(_.read(named)).zip(catalog()).map { (post, options) =>
        if post.link("update").isEmpty then throw new HttpFailure(403)
        new PostEditorPage(post, api, options)
      }
    },
    // #edit-route
    Route.view("/editorial/posts/:id") { context =>
      val named = postNamed(context.pathParams("id"))
      api.editorial(_.read(named)).map(post => new EditorialPostPage(post, api, () => actions.retry()))
    },
    Route.error("/sign-in-required", status = 401) { _ =>
      Future.successful(new ErrorPage(401, actions))
    },
    Route.error("/forbidden", status = 403) { _ =>
      Future.successful(new ErrorPage(403, actions))
    },
    // #public-routes
    Route.view("/") { context =>
      val search = PostSearch.parse(context.queryParams.get, editorial = false)
      val locale = context.locale.map(_.code).getOrElse("en")
      initial.get(s"list $locale ${search.queryString(includeDefaults = true)}")(
        api.posts(_.list(search.wire(Some(locale))))
      ).map(page => new PostListPage(page, search, actions))
    },
    Route.view("/posts/:slug") { context =>
      val slug   = context.pathParams("slug")
      val locale = context.locale.map(_.code).getOrElse("en")
      initial.get(s"post $locale $slug")(api.posts(_.read(slug, Some(locale)))).map(new PostPage(_, locale))
    },
    // #public-routes
    Route.error("/bad-request", status = 400) { _ =>
      Future.successful(new ErrorPage(400, actions))
    },
    Route.error("/not-found", status = 404) { _ =>
      Future.successful(new ErrorPage(404, actions))
    },
    Route.error("/unavailable", status = 503) { _ =>
      Future.successful(new ErrorPage(503, actions))
    }
  )

  val config: RouterConfig = BlogRoutes.config

object BlogRoutes:
  /** The router's configuration: the language is the path's first segment (`/en`, `/de`), and a failed load shows the
    * error page of its status.
    */
  // #config
  val config: RouterConfig = RouterConfig(
    basePath = "/",
    renderErrorsOnServer = true,
    onFailure = {
      case _: RouteFailure.NotMatched => Some("/not-found")
      case RouteFailure.LoadFailed(error, _) =>
        HttpFailure.status(error) match
          case 503 if !error.isInstanceOf[HttpFailure] && !error.isInstanceOf[WebApplicationException] =>
            // Not an answer of the server: a fault of the page, logged where it ran.
            System.err.println(s"Page failed: $error")
            error.printStackTrace()
            Some("/unavailable")
          case 401 => Some("/sign-in-required")
          case 403 => Some("/forbidden")
          case 404 => Some("/not-found")
          case 400 => Some("/bad-request")
          case _   => Some("/unavailable")
    }
  )
  // #config
