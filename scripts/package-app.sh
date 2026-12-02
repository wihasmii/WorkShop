#!/usr/bin/env bash
# Build an end-user Linux app directory (and optionally a .deb) with a bundled Java runtime.
# Layout stays portable so win/mac can reuse the same script with -Pwin / -Pmac on those hosts.
#
# jpackage --module + automatic modules (ical4j) is unreliable, so we assemble an app image
# with jlink for the JVM and a shell launcher on the module path. .deb uses dpkg-deb.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

OS_PROFILE="${WORKSHOP_OS_PROFILE:-${NEXUS_OS_PROFILE:-linux}}"
PACKAGE_TYPE="${WORKSHOP_PACKAGE_TYPE:-${NEXUS_PACKAGE_TYPE:-app-image}}"
JAVA_HOME="${JAVA_HOME:-}"
if [[ -z "$JAVA_HOME" || ! -x "${JAVA_HOME}/bin/jlink" ]]; then
  if [[ -x "$ROOT/.jdks/jdk-21.0.2+13.bak/bin/jlink" ]]; then
    JAVA_HOME="$ROOT/.jdks/jdk-21.0.2+13.bak"
  else
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
  fi
fi
JLINK="${JAVA_HOME}/bin/jlink"

if [[ ! -x "$JLINK" ]]; then
  echo "jlink not found under JAVA_HOME=$JAVA_HOME" >&2
  exit 1
fi

echo "Using JAVA_HOME=$JAVA_HOME"
echo "OS profile=$OS_PROFILE package type=$PACKAGE_TYPE"

./mvnw -q -P"${OS_PROFILE},package-app" package -DskipTests

LIB_DIR="$ROOT/target/dist/lib"
ICAL4J_JAR="$ROOT/lib/ical4j.core-3.2.15.jar"
APP_JAR="$(find "$LIB_DIR" -maxdepth 1 -name 'workshop-*.jar' | head -1)"
if [[ -z "$APP_JAR" || ! -f "$ICAL4J_JAR" ]]; then
  echo "Missing dist jars (workshop and/or ical4j)." >&2
  exit 1
fi

VERSION="$(./mvnw -q -DforceStdout help:evaluate -Dexpression=project.version)"
APP_VERSION="${VERSION%-SNAPSHOT}"
APP_VERSION="${APP_VERSION%%-*}"
if [[ ! "$APP_VERSION" =~ ^[0-9]+(\.[0-9]+)*$ ]]; then
  APP_VERSION="0.1.0"
fi

DEST="$ROOT/target/jpackage"
APP_HOME="$DEST/WorkShop"
rm -rf "$DEST"
mkdir -p "$APP_HOME/bin" "$APP_HOME/lib/app" "$APP_HOME/share/applications"

# java.sql.rowset: required by org.xerial.sqlitejdbc module-info
# java.scripting: required by javafx.fxml
"$JLINK" \
  --add-modules java.base,java.sql,java.sql.rowset,java.scripting,java.logging,java.xml,java.desktop,java.management,java.naming,java.security.jgss,java.security.sasl,jdk.crypto.ec,jdk.unsupported,jdk.localedata \
  --strip-debug \
  --no-header-files \
  --no-man-pages \
  --output "$APP_HOME/runtime"

cp -a "$LIB_DIR"/. "$APP_HOME/lib/app/"
cp -a "$ICAL4J_JAR" "$APP_HOME/lib/app/"

cat > "$APP_HOME/bin/WorkShop" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LIB="$ROOT/lib/app"
MODULE_PATH=""
while IFS= read -r -d '' jar; do
  if [[ -z "$MODULE_PATH" ]]; then
    MODULE_PATH="$jar"
  else
    MODULE_PATH="${MODULE_PATH}:${jar}"
  fi
done < <(find "$LIB" -maxdepth 1 -name '*.jar' -print0 | sort -z)
exec "$ROOT/runtime/bin/java" \
  --module-path "$MODULE_PATH" \
  -Dfile.encoding=UTF-8 \
  -m com.workshop/com.workshop.Main \
  "$@"
EOF
chmod +x "$APP_HOME/bin/WorkShop"
ln -sfn bin/WorkShop "$APP_HOME/WorkShop"

cp "$ROOT/packaging/linux/WorkShop.desktop" "$APP_HOME/share/applications/WorkShop-template.desktop"

cat > "$APP_HOME/bin/install-desktop-entry.sh" <<'EOF'
#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/applications"
mkdir -p "$APP_DIR"
ENTRY="$APP_DIR/WorkShop.desktop"
{
  echo "[Desktop Entry]"
  echo "Name=WorkShop"
  echo "Comment=Offline calendar and projects"
  echo "Exec=\"$ROOT/bin/WorkShop\""
  echo "Terminal=false"
  echo "Type=Application"
  echo "Categories=Office;Calendar;ProjectManagement;"
  echo "StartupWMClass=com.workshop.Main"
} > "$ENTRY"
chmod +x "$ENTRY"
echo "Installed desktop entry: $ENTRY"
EOF
chmod +x "$APP_HOME/bin/install-desktop-entry.sh"

echo "App image: $APP_HOME"
echo "Launch with: $APP_HOME/bin/WorkShop"
echo "Menu install: $APP_HOME/bin/install-desktop-entry.sh"

build_simple_deb() {
  local deb_root="$DEST/deb-root"
  local pkg_name="workshop"
  rm -rf "$deb_root"
  mkdir -p "$deb_root/DEBIAN" \
    "$deb_root/opt/workshop" \
    "$deb_root/usr/share/applications" \
    "$deb_root/usr/bin"
  cp -a "$APP_HOME/." "$deb_root/opt/workshop/"
  cat > "$deb_root/usr/bin/workshop" <<'EOF'
#!/usr/bin/env bash
exec /opt/workshop/bin/WorkShop "$@"
EOF
  chmod +x "$deb_root/usr/bin/workshop"
  cat > "$deb_root/usr/share/applications/WorkShop.desktop" <<'EOF'
[Desktop Entry]
Name=WorkShop
Comment=Offline calendar and projects
Exec=/opt/workshop/bin/WorkShop
Terminal=false
Type=Application
Categories=Office;Calendar;ProjectManagement;
StartupWMClass=com.workshop.Main
EOF
  cat > "$deb_root/DEBIAN/control" <<EOF
Package: $pkg_name
Version: $APP_VERSION
Section: office
Priority: optional
Architecture: amd64
Maintainer: WorkShop
Description: Offline calendar and projects desktop app
EOF
  dpkg-deb --build "$deb_root" "$DEST/workshop_${APP_VERSION}_amd64.deb"
  echo "Wrote $DEST/workshop_${APP_VERSION}_amd64.deb"
}

if [[ "$PACKAGE_TYPE" == "deb" ]]; then
  build_simple_deb
fi

echo "Artifacts under $DEST:"
find "$DEST" -maxdepth 3 \( -type f -o -type l \) | sort | head -80
