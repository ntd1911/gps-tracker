from hashlib import sha256
from pathlib import Path
import json
import ssl

Import("env")

project = Path(env.subst("$PROJECT_DIR"))
output = Path(env.subst("$BUILD_DIR")) / "generated"
output.mkdir(parents=True, exist_ok=True)
source = project / "include" / "tracker-ca.pem"
header = output / "tracker_ca_data.h"
content = "#pragma once\n"
if source.exists():
    pem = source.read_text(encoding="ascii").strip() + "\n"
    der = ssl.PEM_cert_to_DER_cert(pem)
    # A new trust anchor gets a new modem filename; preserve existing certificates.
    name = "tracker-" + sha256(der).hexdigest()[:16] + ".pem"
    content += f'#define TRACKER_CERT_NAME "{name}"\n'
    content += "static const char trackerCert[] = " + json.dumps(pem) + ";\n"
if not header.exists() or header.read_text(encoding="ascii") != content:
    header.write_text(content, encoding="ascii")
env.Append(CPPPATH=[str(output)])
