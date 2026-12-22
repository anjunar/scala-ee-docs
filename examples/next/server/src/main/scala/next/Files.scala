package next

import com.anjunar.scalaee.http.ResourceManager
import com.anjunar.scalaee.servlet.container.{DeploymentInfo, Servlets}

object Files:
  def deployment(bundle: String): DeploymentInfo =
    // #precompressed
    Servlets.deployment.setResourceManager(ResourceManager.directory(bundle).precompressed)
    // #precompressed
