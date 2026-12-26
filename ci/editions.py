"""Verify the packaged classes, Xposed registration, and Android permissions."""
from pathlib import Path
from zipfile import ZipFile
import os, subprocess

outputs = Path('app/build/outputs')
aapt = Path(os.environ['ANDROID_HOME'])/'build-tools/35.0.0/aapt'
for path, full in [
    ('apk/full/release/app-full-release-unsigned.apk', True),
    ('apk/full/debug/app-full-debug.apk', True),
    ('apk/lite/release/app-lite-release-unsigned.apk', False),
    ('bundle/playRelease/app-play-release.aab', False),
]:
    artifact = outputs/path
    with ZipFile(artifact) as package:
        entries = package.namelist()
        dex = b''.join(package.read(f) for f in entries if f.endswith('.dex'))
        assert b'/TaskReader;' in dex
        assert b'/SettingsBackup;' in dex
        for marker in [b'/WaveService;',b'/CardTransition;',b'/CompanionLink;',b'takeTaskSnapshot',b'io/github/libxposed/']:
            assert (marker in dex)==full,(path,marker)
        if full:
            assert package.read('META-INF/xposed/scope.list').strip()==b'com.android.launcher3'
            assert package.read('META-INF/xposed/java_init.list').strip()==b'com.abrendan.webthings.companion.CardTransition'
            assert b'staticScope=true' in package.read('META-INF/xposed/module.prop')
        else:
            assert not any('META-INF/xposed/' in name for name in entries)
        manifest = (package.read('base/manifest/AndroidManifest.xml') if path.endswith('.aab')
                    else subprocess.check_output([aapt,'dump','permissions',artifact]))
        for permission in [b'SYSTEM_ALERT_WINDOW',b'FOREGROUND_SERVICE',b'POST_NOTIFICATIONS']:
            assert (permission in manifest)==full,(path,permission)
        print('Verified',path)
