import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


class RunMavenTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.backend = Path(self.temp.name)
        scripts = self.backend / 'src/test/scripts'
        scripts.mkdir(parents=True)
        self.runner = scripts / 'run-maven.sh'
        shutil.copyfile(Path(__file__).with_name('run-maven.sh'), self.runner)
        (scripts / 'report.sh').write_text(
            '#!/usr/bin/env bash\n'
            'echo generated >> "$1/logs/report-calls"\n'
            'exit "${REPORT_EXIT:-0}"\n'
        )
        self.write_executable(self.backend / 'mvnw', '''#!/usr/bin/env bash
set -eu
attempts=0
if [[ -f attempts ]]; then attempts=$(cat attempts); fi
attempts=$((attempts + 1))
echo "$attempts" > attempts
printf '%s\n' "$*" >> arguments
case "$SCENARIO" in
    throttled)
        if [[ "$attempts" -gt 1 ]]; then exit 0; fi
        ;;
    exhausted) ;;
    test-failure)
        echo '[ERROR] Tests run: 1, Failures: 1, Errors: 0'
        echo 'Expected HTTP status code: 429, received 200'
        exit 7
        ;;
    other-download-error)
        echo '[ERROR] Could not transfer artifact example:plugin:pom:1 from/to central: status code: 404, reason phrase: Not Found (404)'
        exit 8
        ;;
    success) exit 0 ;;
esac
echo '[ERROR] Could not transfer artifact org.codehaus.mojo:exec-maven-plugin:pom:3.5.0 from/to central (https://repo.maven.apache.org/maven2): status code: 429, reason phrase: Too Many Requests (429)'
exit 1
''')
        bin_dir = self.backend / 'bin'
        bin_dir.mkdir()
        self.write_executable(bin_dir / 'git', '#!/usr/bin/env bash\necho test-revision\n')
        self.write_executable(
            bin_dir / 'sleep',
            '#!/usr/bin/env bash\nprintf "%s\\n" "$1" >> delays\n',
        )
        self.env = {**os.environ, 'PATH': f'{bin_dir}{os.pathsep}{os.environ["PATH"]}'}
        self.output = self.backend / 'target/custom-tests/example-test'

    @staticmethod
    def write_executable(path, content):
        path.write_text(content)
        path.chmod(0o755)

    def run_scenario(self, scenario, report_exit=0):
        return subprocess.run(
            ['bash', str(self.runner), 'example-profile', 'example-test', 'test', '-Dexample=value'],
            env={**self.env, 'SCENARIO': scenario, 'REPORT_EXIT': str(report_exit)},
            text=True,
            capture_output=True,
            timeout=10,
        )

    def test_recovers_from_maven_central_throttling(self):
        result = self.run_scenario('throttled')
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertEqual((self.backend / 'attempts').read_text().strip(), '2')
        arguments = (self.backend / 'arguments').read_text().splitlines()
        self.assertIn('-U', arguments[1].split())
        self.assertIn('-Pexample-profile', arguments[1].split())
        self.assertIn('-Dexample=value', arguments[1].split())
        self.assertTrue((self.backend / 'delays').exists())
        self.assertEqual((self.output / 'logs/report-calls').read_text().splitlines(), ['generated'])
        self.assertFalse((self.output / '.run.lock').exists())

    def test_stops_after_bounded_retries_when_central_stays_throttled(self):
        result = self.run_scenario('exhausted')
        self.assertEqual(result.returncode, 1, result.stdout + result.stderr)
        self.assertEqual((self.backend / 'attempts').read_text().strip(), '3')
        self.assertEqual(len((self.backend / 'delays').read_text().splitlines()), 2)
        self.assertFalse((self.output / '.run.lock').exists())

    def test_does_not_retry_test_failures_or_other_download_errors(self):
        for scenario, expected_exit in [('test-failure', 7), ('other-download-error', 8)]:
            with self.subTest(scenario=scenario):
                result = self.run_scenario(scenario)
                self.assertEqual(result.returncode, expected_exit, result.stdout + result.stderr)
                self.assertFalse((self.backend / 'delays').exists())

    def test_preserves_report_failure_after_successful_tests(self):
        result = self.run_scenario('success', report_exit=9)
        self.assertEqual(result.returncode, 9, result.stdout + result.stderr)
        self.assertEqual((self.backend / 'attempts').read_text().strip(), '1')


if __name__ == '__main__':
    unittest.main()
