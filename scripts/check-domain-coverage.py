"""Report and enforce line coverage for the application's domain packages."""
import os
import sys
import xml.etree.ElementTree as ET

report = ET.parse('target/site/jacoco/jacoco.xml').getroot()
packages = [package for package in report.findall('package')
            if package.get('name', '').startswith('com/paylink/')
            and 'domain' in package.get('name', '').split('/')]
counters = [counter for package in packages for counter in package.findall('counter')
            if counter.get('type') == 'LINE']
covered = sum(int(counter.get('covered')) for counter in counters)
missed = sum(int(counter.get('missed')) for counter in counters)
total = covered + missed
if not total:
    raise SystemExit('No domain line coverage found in JaCoCo report')
summary = f'Domain line coverage: {covered}/{total} ({covered / total:.2%}); required: >70%'
print(summary)
if os.environ.get('GITHUB_STEP_SUMMARY'):
    with open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8') as output:
        output.write('### Domain coverage\n\n' + summary + '\n')
if covered * 10 <= total * 7:
    sys.exit('Domain coverage must be greater than 70%')
