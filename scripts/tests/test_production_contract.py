"""P6-02I SC contracts. Synthetic parser/packaging tests are NOT signed RC evidence."""

import copy
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
import warnings
from unittest.mock import patch
import zipfile

ROOT = Path(__file__).resolve().parents[2]
VERIFIER = ROOT / 'scripts/verify-production-apk.ps1'
PACKAGER = ROOT / 'scripts/package-production-release.ps1'
SIGNER = '6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c'
RAW = 'e4b7504216ffe91f4bc9303321c7a2f4e8e72ee20f32dd709086a450fa61c362'
CANONICAL = '66ee8fcc0a12cdc1a30af2f1917c4530c3067d1a86de9511dc895d905eb7af76'
SPEC = importlib.util.spec_from_file_location('production_current_content', ROOT / 'scripts/verify-historical-final2.py')
CONTENT = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(CONTENT)


# Synthetic v1.2.0 source declaration for the historical production tool tests.
# It is deliberately independent of the current app configuration.
FROZEN_CONFIG = '\n'.join(['versionName = "1.2.0"', 'versionCode = 7',
    'applicationId = "com.jason.agentgym"', 'minSdk = 24', 'targetSdk = 37', 'compileSdk = 37'])


def literal(text):
    return "'" + str(text).replace("'", "''") + "'"


PRELUDE = f". {literal(VERIFIER)}\n" + r'''
$ErrorActionPreference = 'Stop'
function Reject([string] $Id, [scriptblock] $Action, [string] $Pattern) {
    try { & $Action; throw "UNEXPECTED_ACCEPT:$Id" } catch {
        if ($_.Exception.Message -like 'UNEXPECTED_ACCEPT:*') { throw }
        if ($_.Exception.Message -notmatch $Pattern) { throw "WRONG_BRANCH:${Id}: $($_.Exception.Message)" }
        Write-Output "REJECT ${Id}: $($_.Exception.Message)"
    }
}
'''


class ProductionContractTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory(prefix='agentgym-production-contract-')
        self.addCleanup(self.directory.cleanup)
        self.temp = Path(self.directory.name)
        historical = self.temp / 'historical-final2.json'
        historical.write_bytes(CONTENT.producer.encoded(CONTENT.producer.build()[0]))
        asset_patch = patch.object(CONTENT, 'ASSET', historical)
        asset_patch.start()
        self.addCleanup(asset_patch.stop)
        self.frozen = self.temp / 'historical-source'
        (self.frozen / 'scripts').mkdir(parents=True)
        (self.frozen / 'app').mkdir()
        (self.frozen / 'app/build.gradle.kts').write_text(FROZEN_CONFIG, encoding='utf-8')
        db = self.frozen / 'app/src/main/java/com/jason/agentgym/core/database/AppDatabase.kt'
        db.parent.mkdir(parents=True)
        db.write_text('version = 10', encoding='utf-8')
        for script in [VERIFIER, PACKAGER]:
            shutil.copyfile(script, self.frozen / 'scripts' / script.name)

    def ps(self, body, timeout=60):
        script = self.temp / 'harness.ps1'
        script.write_text(PRELUDE + body, encoding='utf-8')
        p = subprocess.run(['pwsh', '-NoProfile', '-File', str(script)], capture_output=True,
                           text=True, encoding='utf-8', timeout=timeout)
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
        return p.stdout

    def test_P01_mock_parser_accepts_current_badging_and_single_signer(self):
        signature = ('Verifies\nNumber of signers: 1\n'
                     'Verified using v1 scheme (JAR signing): false\n'
                     'Verified using v2 scheme (APK Signature Scheme v2): true\n'
                     'Verified using v3 scheme: false\nVerified using v3.1 scheme: false\n'
                     'Verified using v4 scheme: false\n'
                     f'V2 Signer: certificate SHA-256 digest: {SIGNER}\n')
        path = self.temp / 'signature.txt'; path.write_text(signature)
        badging = ("package: name='com.jason.agentgym' versionCode='7' versionName='1.2.0' compileSdkVersion='37'\n"
                   "sdkVersion:'24'\ntargetSdkVersion:'37'\nlaunchable-activity: name='com.jason.agentgym.MainActivity'\n")
        bp = self.temp / 'badging.txt'; bp.write_text(badging)
        self.ps(f"Assert-AGSignature (Get-Content -Raw {literal(path)})\n"
                f"Assert-AGBadging (Get-Content -Raw {literal(bp)}) '1.2.0' 7\n")

    def test_N01_badging_fields_missing_wrong_and_version_mismatch(self):
        base = ("package: name='com.jason.agentgym' versionCode='7' versionName='1.2.0' compileSdkVersion='37'\n"
                "sdkVersion:'24'\ntargetSdkVersion:'37'\nlaunchable-activity: name='com.jason.agentgym.MainActivity'\n")
        mutations = [('applicationId', 'com.jason.agentgym', 'evil.package'),
                     ('versionCode', "versionCode='7'", "versionCode='6'"),
                     ('versionName', "versionName='1.2.0'", "versionName='1.1.1'"),
                     ('minSdk', "sdkVersion:'24'", "sdkVersion:'23'"),
                     ('targetSdk', "targetSdkVersion:'37'", "targetSdkVersion:'36'"),
                     ('compileSdk', "compileSdkVersion='37'", "compileSdkVersion='36'")]
        body = ''
        for key, old, new in mutations:
            for label, replacement in [('wrong', new), ('missing', '')]:
                path = self.temp / f'{key}-{label}.txt'; path.write_text(base.replace(old, replacement))
                body += f"Reject 'N01-{key}-{label}' {{ Assert-AGBadging (Get-Content -Raw {literal(path)}) '1.2.0' 7 }} 'mismatch|missing'\n"
        self.assertEqual(self.ps(body).count('REJECT'), 12)

    def test_N02_signature_parsing_refuses_extra_wrong_missing_and_unsigned(self):
        base = ('Verifies\nNumber of signers: 1\nVerified using v1 scheme: false\n'
                'Verified using v2 scheme: true\nVerified using v3 scheme: false\n'
                f'Verified using v3.1 scheme: false\nVerified using v4 scheme: false\nSigner #1: certificate SHA-256 digest: {SIGNER}\n')
        variants = {
            'wrong': base.replace(SIGNER, '0' * 64),
            'debug': base.replace(SIGNER, 'f10998a53bf0805f1bccbf74b62a1a2b6d26f53815d236874e9892cd4e705aef'),
            'extra-count': base.replace('Number of signers: 1', 'Number of signers: 2'),
            'extra-cert': base + 'Signer #2: certificate SHA-256 digest: ' + '0' * 64 + '\n',
            'extra-same-cert': base + f'Signer #2: certificate SHA-256 digest: {SIGNER}\n',
            'unknown-signer': base + f'Unknown signer: certificate SHA-256 digest: {SIGNER}\n',
            'missing-cert': base.replace(f'Signer #1: certificate SHA-256 digest: {SIGNER}\n', ''),
            'missing-count': base.replace('Number of signers: 1\n', ''),
            'unparseable': 'DOES NOT VERIFY',
            'v2-false': base.replace('v2 scheme: true', 'v2 scheme: false'),
            'missing-scheme': base.replace('Verified using v4 scheme: false\n', ''),
        }
        body = ''
        for label, text in variants.items():
            path = self.temp / f'{label}.txt'; path.write_text(text)
            body += f"Reject 'N02-{label}' {{ Assert-AGSignature (Get-Content -Raw {literal(path)}) }} 'signer|Signer|Signature|signature'\n"
        self.assertEqual(self.ps(body).count('REJECT'), len(variants))

    def expected_metadata(self):
        return dict(schemaVersion=1, identityMode='Current', versionName='1.2.0', versionCode=7,
                    applicationId='com.jason.agentgym', sourceCommit='a' * 40, gitCommit='a' * 40,
                    sourceInputSha256='b' * 64, buildReceiptSha256='c' * 64, unsignedApkSha256='d' * 64,
                    minSdk=24, targetSdk=37, compileSdk=37, databaseVersion=10,
                    databaseVersionBasis='SOURCE_DECLARATION_PENDING_SIGNED_DEVICE_VALIDATION',
                    contentVersion='3.0+5caceca4e4c9.p6-02g-final2-closure1',
                    bundledAssetSha256=RAW, contentCanonicalSha256=CANONICAL, evidence='docs/evidence/example.json')

    def test_N04_all_metadata_fields_missing_type_and_tamper(self):
        expected = self.expected_metadata()
        expected_path = self.temp / 'expected.json'; expected_path.write_text(json.dumps(expected))
        actual = dict(expected, apk=dict(file='AgentGym-1.2.0.apk', sizeBytes=123, sha256='e' * 64),
                      signing=dict(certificateSha256=SIGNER), evidence='docs/evidence/example.json')
        body = f"$expected = Get-Content -Raw {literal(expected_path)} | ConvertFrom-Json -AsHashtable\n"
        valid = self.temp / 'valid.json'; valid.write_text(json.dumps(actual))
        body += f"Assert-AGMetadata (Get-AGJson {literal(valid)}) $expected 'AgentGym-1.2.0.apk' ('e'*64) 123\n"
        mutations = []
        for field, value in actual.items():
            missing = copy.deepcopy(actual); del missing[field]
            mutations.append((field + '-missing', missing))
            wrong = copy.deepcopy(actual); wrong[field] = False if isinstance(value, str) else 'wrong-type'
            mutations.append((field + '-type', wrong))
            if field in expected:
                wrong = copy.deepcopy(actual); wrong[field] = 'tampered' if isinstance(value, str) else value + 1
                mutations.append((field + '-tamper', wrong))
        for field in actual['apk']:
            for kind in ['missing', 'type', 'tamper']:
                wrong = copy.deepcopy(actual)
                if kind == 'missing': del wrong['apk'][field]
                elif kind == 'type': wrong['apk'][field] = False
                else: wrong['apk'][field] = 124 if field == 'sizeBytes' else 'tampered'
                mutations.append(('apk-' + field + '-' + kind, wrong))
        for value in [None, False, '0' * 64]:
            wrong = copy.deepcopy(actual); wrong['signing']['certificateSha256'] = value
            mutations.append(('certificate-' + str(value), wrong))
        for i, (label, metadata) in enumerate(mutations):
            path = self.temp / f'bad-{i}.json'; path.write_text(json.dumps(metadata))
            body += f"Reject 'N04-{label}' {{ Assert-AGMetadata (Get-AGJson {literal(path)}) $expected 'AgentGym-1.2.0.apk' ('e'*64) 123 }} 'Metadata'\n"
        self.assertEqual(self.ps(body).count('REJECT'), len(mutations))

    def test_N04_sidecar_hash_name_format_and_missing(self):
        good = self.temp / 'good.sha256'; good.write_text('a' * 64 + '  AgentGym-1.2.0.apk\n')
        body = f"Assert-AGSidecar {literal(good)} ('a'*64) 'AgentGym-1.2.0.apk'\n"
        for i, text in enumerate(['b' * 64 + '  AgentGym-1.2.0.apk\n', 'a' * 64 + '  wrong.apk\n',
                                  'a' * 64 + ' AgentGym-1.2.0.apk\n', good.read_text() + 'extra\n']):
            path = self.temp / f'bad-{i}.sha256'; path.write_text(text)
            body += f"Reject 'sidecar-{i}' {{ Assert-AGSidecar {literal(path)} ('a'*64) 'AgentGym-1.2.0.apk' }} 'Sidecar'\n"
        self.assertEqual(self.ps(body).count('REJECT'), 4)

    def test_N03_unique_asset_old_raw_same_json_bytes_and_missing(self):
        identity = json.loads(CONTENT.REPORT.read_bytes())
        for label, entries in [('missing', []), ('duplicate', [CONTENT.ASSET.read_bytes()] * 2),
                               ('old', [b'{}']), ('whitespace', [CONTENT.ASSET.read_bytes() + b'\n'])]:
            path = self.temp / f'{label}.apk'
            with zipfile.ZipFile(path, 'w') as archive:
                for data in entries:
                    with warnings.catch_warnings():
                        warnings.simplefilter('ignore', UserWarning)
                        archive.writestr(CONTENT.ENTRY, data)
            with self.subTest(label=label), self.assertRaises(ValueError): CONTENT.verify_apk(path, identity)
            self.ps(f"Reject 'N03-{label}' {{ Assert-AGAsset {literal(path)} {literal(RAW)} }} 'asset|SHA256'\n")

    def test_N03_full_content_version_counts_questions_and_canonical(self):
        base = json.loads(CONTENT.ASSET.read_bytes())
        variants = []
        changed = copy.deepcopy(base); changed['contentVersion'] = 'old'; variants.append(changed)
        changed = copy.deepcopy(base); changed['questions'].pop(); variants.append(changed)
        changed = copy.deepcopy(base); changed['questions'][0]['explanation'] = 'tampered'; variants.append(changed)
        changed = copy.deepcopy(base); CONTENT.producer.points(changed)[0]['cards'][0]['blocks'].pop(); variants.append(changed)
        for i, package in enumerate(variants):
            path = self.temp / f'changed-{i}.json'; path.write_bytes(CONTENT.producer.encoded(package))
            with self.subTest(i=i), self.assertRaisesRegex(ValueError, 'full JSON'): CONTENT.verify_current(path)
        built = CONTENT.producer.build()
        with patch.object(CONTENT.producer, 'build', return_value=built), patch.object(CONTENT.producer.mc, 'canonical_sha256', return_value='0' * 64):
            with self.assertRaisesRegex(ValueError, 'canonical'): CONTENT.verify_current()

    def test_N05_native_failure_missing_tool_timeout_and_illegal_json(self):
        bad_json = self.temp / 'bad.json'; bad_json.write_text('{')
        body = f"Reject 'missing-json' {{ Get-AGJson {literal(self.temp / 'missing.json')} }} 'missing'\n"
        body += f"Reject 'illegal-json' {{ Get-AGJson {literal(bad_json)} }} 'JSON|Json'\n"
        body += "Reject 'missing-tool' { Invoke-AGNative 'agentgym-tool-does-not-exist-9471' @() } 'start|specified|cannot|error'\n"
        body += f"Reject 'exit-7' {{ Invoke-AGNative {literal(sys.executable)} @('-c', 'import sys; sys.exit(7)') }} 'exit 7'\n"
        body += f"Reject 'timeout' {{ Invoke-AGNative {literal(sys.executable)} @('-c', 'import time; time.sleep(5)') 1 }} 'timeout'\n"
        self.assertEqual(self.ps(body).count('REJECT'), 5)

    def test_N05_producer_failure_propagates(self):
        with patch.object(CONTENT.producer, 'build', side_effect=ValueError('controlled producer failure')):
            with self.assertRaisesRegex(ValueError, 'producer failure'): CONTENT.verify_current()

    def cli(self, *args, script=VERIFIER, cwd=None):
        if script in [VERIFIER, PACKAGER]:
            script = self.frozen / 'scripts' / script.name
        return subprocess.run(['pwsh', '-NoProfile', '-File', str(script), *map(str, args)],
                              cwd=cwd, capture_output=True, text=True, encoding='utf-8', timeout=60)

    def test_N06_current_cannot_downgrade_or_mix_historical_expectations(self):
        for args, message in [(['-ExpectedVersionName', '1.1.1'], 'versionName'),
                              (['-ExpectedVersionCode', '5'], 'versionCode'),
                              (['-ExpectedAssetSha256', '8c15dc87e3dfb33bff5f5c6ccfdbaf0e4ea084c2843898a566024c2e584e9a52'], 'asset'),
                              (['-ExpectedSignerSha256', '0' * 64], 'signer'),
                              (['-IdentityMode', 'HistoricalV111'], 'complete explicit'),
                              (['-IdentityMode', 'HistoricalV111', '-ExpectedVersionName', '1.1.1', '-ExpectedVersionCode', '6', '-ExpectedSignerSha256', SIGNER, '-BuildReceipt', 'mixed.json'], 'mixed')]:
            with self.subTest(args=args):
                p = self.cli(*args); self.assertNotEqual(p.returncode, 0); self.assertIn(message, p.stderr)
                self.assertNotIn('STATIC PASS', p.stdout)

    def test_N01_source_config_missing_wrong_version_sdk_and_db(self):
        folder = self.temp / 'source'; (folder / 'app').mkdir(parents=True)
        db = folder / 'app/src/main/java/com/jason/agentgym/core/database/AppDatabase.kt'
        db.parent.mkdir(parents=True); db.write_text('version = 10')
        config = FROZEN_CONFIG
        body = ''
        for i, (old, new) in enumerate([('versionName = "1.2.0"', 'versionName = "1.1.1"'),
                                       ('versionCode = 7', 'versionCode = 5'),
                                       ('minSdk = 24', 'minSdk = 23'),
                                       ('compileSdk = 37', 'compileSdk = 36'),
                                       ('targetSdk = 37', 'targetSdk = 36'),
                                       ('applicationId = "com.jason.agentgym"', '')]):
            path = self.temp / f'config-{i}.txt'; path.write_text(config.replace(old, new))
            body += f"Copy-Item -LiteralPath {literal(path)} -Destination {literal(folder / 'app/build.gradle.kts')} -Force\n"
            body += f"Reject 'source-{i}' {{ Get-AGCurrentConfig {literal(folder)} }} 'source mismatch'\n"
        body += f"Copy-Item -LiteralPath {literal(self.frozen / 'app/build.gradle.kts')} -Destination {literal(folder / 'app/build.gradle.kts')} -Force\n"
        body += f"Set-Content -LiteralPath {literal(db)} -Value 'version = 9'\nReject 'database' {{ Get-AGCurrentConfig {literal(folder)} }} 'database version'\n"
        self.assertEqual(self.ps(body).count('REJECT'), 7)

    def test_N07_stale_dist_rejected_before_reusing_any_artifact(self):
        stale = self.temp / 'dist'; stale.mkdir(); (stale / 'old.apk').write_bytes(b'old')
        p = self.cli('-OutputDirectory', stale, script=PACKAGER)
        self.assertNotEqual(p.returncode, 0); self.assertIn('stale/frozen', p.stderr)
        self.assertEqual((stale / 'old.apk').read_bytes(), b'old')
        self.assertNotIn('STATIC PASS', p.stdout)
        stale_receipt=self.temp/'stale-receipt.json';stale_receipt.write_text('{"status":"OLD_PASS"}')
        rejected=self.cli('-Receipt',stale_receipt)
        self.assertNotEqual(rejected.returncode,0);self.assertIn('Receipt already exists',rejected.stderr)
        self.assertEqual(json.loads(stale_receipt.read_text()),dict(status='OLD_PASS'))

    def test_N07_child_failure_propagates_and_preserves_invalid_stage(self):
        scripts = self.temp / 'scripts'; scripts.mkdir(); shutil.copyfile(PACKAGER, scripts / PACKAGER.name)
        app = self.temp / 'app'; app.mkdir(); (app / 'build.gradle.kts').write_text(FROZEN_CONFIG, encoding='utf-8')
        (scripts / VERIFIER.name).write_text("Write-Error 'CONTROLLED_CHILD_EXIT_9'; exit 9\n")
        dest = self.temp / 'output'
        p = self.cli('-OutputDirectory', dest, script=scripts / PACKAGER.name)
        self.assertNotEqual(p.returncode, 0); self.assertIn('verification failed', p.stderr)
        self.assertFalse(dest.exists()); self.assertTrue(list(self.temp.glob('.INVALID-production-*')))
        self.assertNotIn('STATIC PASS', p.stdout)

    def test_source_manifest_is_independent_and_refuses_dirty_or_untracked_inputs(self):
        repo = self.temp / 'repo'; (repo / 'app').mkdir(parents=True)
        source = repo / 'app/input.txt'; source.write_bytes(b'frozen source\n')
        def git(*args):
            return subprocess.check_output(['git', '-C', str(repo), *args], stderr=subprocess.STDOUT, text=True).strip()
        git('init', '-q'); git('add', 'app/input.txt')
        git('-c', 'user.name=Contract Fixture', '-c', 'user.email=fixture@example.invalid', 'commit', '-qm', 'synthetic source fixture')
        commit = git('rev-parse', 'HEAD')
        manifest = 'app/input.txt\t' + hashlib.sha256(source.read_bytes()).hexdigest() + '\n'
        expected = hashlib.sha256(manifest.encode()).hexdigest()
        self.ps(f"Assert-AG ((Get-AGSourceInputSha {literal(repo)} '{commit}') -ceq '{expected}') 'manifest mismatch'\n")
        source.write_bytes(b'dirty\n')
        self.ps(f"Reject 'dirty' {{ Get-AGSourceInputSha {literal(repo)} '{commit}' }} 'Tool failed'\n")
        git('add', 'app/input.txt')
        source.write_bytes(b'frozen source\n')
        self.ps(f"Reject 'staged' {{ Get-AGSourceInputSha {literal(repo)} '{commit}' }} 'Tool failed'\n")
        git('restore', '--staged', 'app/input.txt')
        (repo / 'app/unknown.txt').write_text('untracked')
        self.ps(f"Reject 'untracked' {{ Get-AGSourceInputSha {literal(repo)} '{commit}' }} 'Untracked'\n")
        self.ps(f"Reject 'unknown-source' {{ Get-AGSourceInputSha {literal(repo)} ('0'*40) }} 'Tool failed'\n")

    def test_build_receipt_fields_are_required_and_not_metadata_authority(self):
        valid = dict(schemaVersion=1, sourceCommit='a'*40, sourceInputSha256='b'*64,
                     apkSha256='c'*64, cleanSource=True, unsignedApkSha256='d'*64,
                     buildCommand='gradle assembleRelease', evidence='build/production/build.log')
        mutations=[]
        for field in valid:
            missing=dict(valid); del missing[field]; mutations.append((field+'-missing',missing))
            wrong=dict(valid);wrong[field]=False if isinstance(valid[field],str) else 'wrong';mutations.append((field+'-type',wrong))
        for field in ['sourceCommit','sourceInputSha256','apkSha256']:
            wrong=dict(valid);wrong[field]='0'*len(valid[field]);mutations.append((field+'-tamper',wrong))
        good=self.temp/'build-good.json';good.write_text(json.dumps(valid))
        body=f"Assert-AGBuildReceipt (Get-AGJson {literal(good)}) ('a'*40) ('b'*64) ('c'*64)\n"
        for i,(label,value) in enumerate(mutations):
            path=self.temp/f'build-bad-{i}.json';path.write_text(json.dumps(value))
            body+=f"Reject '{label}' {{ Assert-AGBuildReceipt (Get-AGJson {literal(path)}) ('a'*40) ('b'*64) ('c'*64) }} 'Build receipt'\n"
        self.assertEqual(self.ps(body).count('REJECT'),len(mutations))

    def packaging_fixture(self):
        """Deliberately fake verifier transport; real contract functions check the copied triples."""
        fixture=self.temp/'mock-packaging';scripts=fixture/'scripts';scripts.mkdir(parents=True)
        shutil.copyfile(PACKAGER,scripts/PACKAGER.name)
        (fixture/'app').mkdir();(fixture/'app/build.gradle.kts').write_text(FROZEN_CONFIG,encoding='utf-8')
        apk=fixture/'synthetic-not-an-android-apk.bin';apk.write_bytes(b'MOCK PACKAGING TRANSPORT ONLY')
        build=fixture/'build.json';build.write_text(json.dumps(dict(evidence='synthetic/NOT_SIGNED_RC')))
        expected=fixture/'trusted-synthetic-expectations.json';expected.write_text(json.dumps(self.expected_metadata()))
        stub=r'''
param($Apk,$Receipt,$Metadata)
$saved=@{apk=$Apk;receipt=$Receipt;metadata=$Metadata}
DOT_SOURCE
$expected=Get-Content -LiteralPath EXPECTED -Raw | ConvertFrom-Json -AsHashtable
$sha=Get-AGSha $saved.apk
if ($saved.metadata) {
    if ($env:AGENTGYM_CONTRACT_TEST_TAMPER -eq 'sidecar') { [IO.File]::WriteAllText(($saved.apk+'.sha256'),'TAMPER') }
    if ($env:AGENTGYM_CONTRACT_TEST_TAMPER -eq 'metadata') {
        $bad=Get-AGJson $saved.metadata; $bad.versionName='tampered'; $bad|ConvertTo-Json -Depth 8|Set-Content -LiteralPath $saved.metadata
    }
    if ($env:AGENTGYM_CONTRACT_TEST_TAMPER -eq 'after-move' -and $saved.apk -notmatch '\.INVALID-production-') { [IO.File]::WriteAllText(($saved.apk+'.sha256'),'TAMPER_AFTER_MOVE') }
    Assert-AGMetadata (Get-AGJson $saved.metadata) $expected $saved.apk $sha ((Get-Item -LiteralPath $saved.apk).Length)
    Assert-AGSidecar ($saved.apk+'.sha256') $sha ([IO.Path]::GetFileName($saved.apk))
}
if ($saved.receipt) {
    [ordered]@{status='STATIC_IDENTITY_VERIFIED';identityMode='Current';apkSha256=$sha;expectedMetadata=$expected}|ConvertTo-Json -Depth 8|Set-Content -LiteralPath $saved.receipt
}
exit 0
'''.replace('DOT_SOURCE',f'. {literal(VERIFIER)}').replace('EXPECTED',literal(expected))
        (scripts/VERIFIER.name).write_text(stub,encoding='utf-8')
        return fixture,scripts/PACKAGER.name,apk,build

    def test_P01_mock_packaging_copies_exactly_three_files_without_changing_input(self):
        fixture,packager,apk,build=self.packaging_fixture();original=apk.read_bytes();dest=fixture/'output'
        p=self.cli('-Apk',apk,'-BuildReceipt',build,'-ExpectedSourceCommit','a'*40,'-OutputDirectory',dest,script=packager)
        self.assertEqual(p.returncode,0,p.stdout+p.stderr)
        self.assertEqual(sorted(x.name for x in dest.iterdir()),['AgentGym-1.2.0-metadata.json','AgentGym-1.2.0.apk','AgentGym-1.2.0.apk.sha256'])
        self.assertEqual((dest/'AgentGym-1.2.0.apk').read_bytes(),original);self.assertEqual(apk.read_bytes(),original)

    def test_N07_copy_drift_is_rejected_without_touching_source(self):
        fixture,packager,apk,build=self.packaging_fixture();original=apk.read_bytes();dest=fixture/'output'
        body=r'''
function Copy-Item { param($LiteralPath,$Destination)
    Microsoft.PowerShell.Management\Copy-Item -LiteralPath $LiteralPath -Destination $Destination
    Add-Content -LiteralPath $Destination -Value 'CONTROLLED_COPY_TAMPER'
}
'''
        body+=f"& {literal(packager)} -Apk {literal(apk)} -BuildReceipt {literal(build)} -ExpectedSourceCommit ('a'*40) -OutputDirectory {literal(dest)}\nexit $LASTEXITCODE\n"
        script=self.temp/'copy-tamper.ps1';script.write_text(body,encoding='utf-8')
        p=subprocess.run(['pwsh','-NoProfile','-File',str(script)],capture_output=True,text=True,encoding='utf-8',timeout=60)
        self.assertNotEqual(p.returncode,0);self.assertIn('APK drift during copy',p.stderr)
        self.assertFalse(dest.exists());self.assertEqual(apk.read_bytes(),original)

    def test_N07_sidecar_metadata_and_after_move_drift_leave_only_invalid_output(self):
        fixture,packager,apk,build=self.packaging_fixture()
        for kind in ['sidecar','metadata','after-move']:
            dest=fixture/('output-'+kind)
            p=subprocess.run(['pwsh','-NoProfile','-File',str(packager),'-Apk',str(apk),'-BuildReceipt',str(build),
                              '-ExpectedSourceCommit','a'*40,'-OutputDirectory',str(dest)],
                             env=dict(os.environ,AGENTGYM_CONTRACT_TEST_TAMPER=kind),capture_output=True,text=True,encoding='utf-8',timeout=60)
            with self.subTest(kind=kind):
                self.assertNotEqual(p.returncode,0,p.stdout+p.stderr)
                self.assertIn('verification failed',p.stderr.lower())
                self.assertFalse(dest.exists());self.assertNotIn('STATIC PASS:',p.stdout)

    @unittest.skipUnless(os.environ.get('AGENTGYM_TEST_OFFICIAL_APK'), 'Optional real published APK; parser fixtures do not replace this check')
    def test_P02_real_frozen_v111_apk(self):
        p = self.cli('-IdentityMode', 'HistoricalV111', '-Apk', os.environ['AGENTGYM_TEST_OFFICIAL_APK'],
                     '-ExpectedVersionName', '1.1.1', '-ExpectedVersionCode', '6', '-ExpectedSignerSha256', SIGNER)
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr); self.assertIn('mode=HistoricalV111', p.stdout)

    @unittest.skipUnless(os.environ.get('AGENTGYM_TEST_OFFICIAL_APK'), 'Optional real published APK')
    def test_N02_real_corrupted_signature_rejected_at_signature_tool(self):
        target = self.temp / 'corrupted.apk'; shutil.copyfile(os.environ['AGENTGYM_TEST_OFFICIAL_APK'], target)
        with zipfile.ZipFile(target, 'a') as archive: archive.writestr('controlled-tamper.txt', b'not a signed RC')
        p = self.cli('-IdentityMode', 'HistoricalV111', '-Apk', target,
                     '-ExpectedVersionName', '1.1.1', '-ExpectedVersionCode', '6', '-ExpectedSignerSha256', SIGNER)
        self.assertNotEqual(p.returncode, 0); self.assertIn('Tool failed', p.stderr)
        self.assertIn('apksigner', p.stderr); self.assertNotIn('STATIC PASS', p.stdout)


if __name__ == '__main__':
    unittest.main()
