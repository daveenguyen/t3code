const { AndroidConfig, withAndroidManifest } = require("expo/config-plugins");

module.exports = (config) =>
  withAndroidManifest(config, (next) => {
    const manifest = next.modResults.manifest;
    manifest["uses-feature"] ??= [];
    if (
      !manifest["uses-feature"].some(
        (feature) => feature.$["android:name"] === "android.software.xr.api.spatial",
      )
    ) {
      manifest["uses-feature"].push({
        $: { "android:name": "android.software.xr.api.spatial", "android:required": "false" },
      });
    }
    const application = AndroidConfig.Manifest.getMainApplicationOrThrow(next.modResults);
    application.property ??= [];
    application.property = application.property.filter(
      (property) => property.$["android:name"] !== "android.window.PROPERTY_XR_ACTIVITY_START_MODE",
    );
    application.property.push({
      $: {
        "android:name": "android.window.PROPERTY_XR_ACTIVITY_START_MODE",
        "android:value": "XR_ACTIVITY_START_MODE_HOME_SPACE_MANAGED",
      },
    });
    return next;
  });
