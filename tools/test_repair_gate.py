"""Offline synthetic fixtures only. No project reports, Gradle, device or network."""

import json
import os
from pathlib import Path
import tempfile
import unittest

import repair_gate as gate


CP = 'MRP-S099-B099-C099'
MARK = f'MRP4: {CP} CLOSED R=1/2 V=0/1 O=1/3 Next=S100/B100 IDs=RPR-0001:VERIFIED,VER-0001:PARTIAL'
SUITE = 'com.qusay.netiscontroller.ExampleTest'
SOURCE = 'app/src/main/java/com/qusay/netiscontroller/Example.kt'
TEST = 'app/src/test/java/com/qusay/netiscontroller/ExampleTest.kt'
START = '2027-01-02T08:00:00+03:00'
END = '2027-01-02T08:05:00+03:00'
XML = (f'<testsuite name="{SUITE}" tests="2" failures="0" errors="0" skipped="0">'
       f'<testcase classname="{SUITE}" name="b"/><testcase classname="{SUITE}" name="a"/></testsuite>')


class Fixtures(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)

    def put(self, name, text):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding='utf-8')
        return path


class RecordTests(Fixtures):
    def setUp(self):
        super().setUp()
        self.put('REPAIR_PROTOCOL.md', '# Test v4.0\n**FAST REPAIR MODE v4.0**\n')
        self.register = f'# Test v4.0\n## Active — restore first\n### Run {CP}\n{MARK}\n## History\n'
        self.register += self.row('RPR-0001', 'VERIFIED') + self.row('RPR-0002', 'BLOCKED_EXTERNAL')
        self.register += self.row('VER-0001', 'PARTIAL') + self.row('EXT-0001', 'NEEDS_OWNER_DECISION')
        self.audit = f'old evidence\n### {CP} · outcome\n{MARK}\nC099 is mentioned twice.\n'
        self.handoff = f'## MASTER REPAIR PROGRAM · run · {CP}\n{MARK}\n'
        for n, title in enumerate(gate.SECTIONS, 1):
            self.handoff += f'### {n}. {title}\nDetails {n}\n'
        self.put('REPAIR_REGISTER.md', self.register)
        self.put('AUDIT_REPORT.md', self.audit)
        self.put('HANDOFF.md', self.handoff)

    @staticmethod
    def row(key, state):
        return f'| {key} | ref | P2 | type | title | src | {state} | dep | batch | cases | C099 | next |\n'

    def test_semantic_counts_ignore_prose_and_external_rows(self):
        summary = gate.records(self.root, CP, closed=True, focus=['VER-0001'], holds=True)
        self.assertEqual(summary['counts'], 'R=1/2 V=0/1 O=1/3')
        self.assertEqual(set(summary['holds']), {'RPR-0002', 'EXT-0001'})
        self.assertEqual(summary['focus']['VER-0001']['status'], 'PARTIAL')
        self.assertEqual(gate.records(self.root, CP, base=summary['base'])['next'], 'S100/B100')

    def test_version_must_be_active_not_a_historical_mention(self):
        for text in ['', '# Test v3.0\n\n**FAST REPAIR MODE v3.0**\n## History\nFAST REPAIR MODE v4.0',
                     '# Test v4.0\n**FAST REPAIR MODE v4.01**']:
            self.put('REPAIR_PROTOCOL.md', text)
            with self.assertRaises(ValueError):
                gate.records(self.root, CP)

    def test_prefix_token_rejects_mutated_protocol_or_handoff(self):
        base = gate.records(self.root, CP)['base']
        self.put('HANDOFF.md', self.handoff.replace('Details 3', 'Edited 3'))
        with self.assertRaises(ValueError):
            gate.records(self.root, CP, base=base)
        self.put('HANDOFF.md', self.handoff)
        self.put('REPAIR_PROTOCOL.md', '# Test v4.0\n\n**FAST REPAIR MODE v4.0**\nChanged')
        with self.assertRaises(ValueError):
            gate.records(self.root, CP, base=base)

    def test_open_checkpoint_is_never_a_closed_handoff(self):
        for name, text in [('REPAIR_REGISTER.md', self.register), ('AUDIT_REPORT.md', self.audit)]:
            self.put(name, text.replace('CLOSED', 'OPEN'))
        self.put('HANDOFF.md', self.handoff.replace(CP, 'MRP-ADM-C098'))
        self.assertEqual(gate.records(self.root, CP)['state'], 'OPEN')
        with self.assertRaises(ValueError):
            gate.records(self.root, CP, closed=True)

    def test_reject_bad_ledgers_and_status_disagreement(self):
        for content in [self.register + self.row('RPR-0001', 'VERIFIED'),
                        self.register.replace('RPR-0002', 'RPR-0003'),
                        self.register.replace('| PARTIAL |', '| PENDING |'),
                        self.register.replace('| PARTIAL |', '| UNKNOWN |'),
                        self.register.replace(' | src |', ' |'),
                        self.register.replace('| VERIFIED |', '| PENDING |'),
                        self.register.replace('RPR-0002', 'RPR-nope')]:
            with self.subTest(size=len(content)), self.assertRaises(ValueError):
                self.put('REPAIR_REGISTER.md', content)
                gate.records(self.root, CP)

    def test_exclusions_require_evidence_and_tracked_replacement(self):
        for state in ('DUPLICATE', 'SUPERSEDED', 'NOT_A_DEFECT'):
            row = self.row('RPR-0003', state).replace('| dep |', '| RPR-0001 |')
            self.put('REPAIR_REGISTER.md', self.register + row)
            self.assertEqual(gate.records(self.root, CP)['counts'], 'R=1/2 V=0/1 O=1/3')
            self.put('REPAIR_REGISTER.md', self.register + row.replace('| C099 |', '| - |'))
            with self.assertRaises(ValueError):
                gate.records(self.root, CP)
        self.put('REPAIR_REGISTER.md', self.register + self.row('RPR-0003', 'DUPLICATE'))
        with self.assertRaises(ValueError):
            gate.records(self.root, CP)

    def test_invalid_or_divergent_handoff(self):
        for text in [self.handoff.replace('S100/B100', 'S100/B101'), self.handoff.replace('### 2.', '### 3.'),
                     self.handoff.replace('Details 5', ''), self.handoff + '### 6. surprise\n',
                     self.handoff.replace('O=1/3', 'O=3/3'), self.handoff + self.handoff]:
            self.put('HANDOFF.md', text)
            with self.assertRaises(ValueError):
                gate.records(self.root, CP)

    def test_stale_checkpoint_and_changed_history(self):
        base = gate.records(self.root, CP)['base']
        self.put('AUDIT_REPORT.md', self.audit + '### MRP-ADM-C100\n')
        with self.assertRaises(ValueError):
            gate.records(self.root, CP)
        self.put('AUDIT_REPORT.md', self.audit.replace('old evidence', 'new evidence'))
        with self.assertRaises(ValueError):
            gate.records(self.root, CP, base=base)
        with self.assertRaises(ValueError):
            gate.records(self.root, 'MRP-ADM-C098')

    def test_interrupted_active_pointer_cannot_fall_back_to_history(self):
        self.put('REPAIR_REGISTER.md', self.register.replace('### Run', '### Interrupted\n## Old\n### Run'))
        with self.assertRaises(ValueError):
            gate.records(self.root, CP)


class ReportTests(Fixtures):
    def setUp(self):
        super().setUp()
        for path in (*gate.CONFIG, SOURCE, TEST):
            self.put(path, 'synthetic input')
        self.plan = {'inputs': [SOURCE, TEST], 'suites': {SUITE: {'ids': ['VER-0001'], 'cases': ['a', 'b']}}}
        self.before = gate.stamp(self.root, self.plan)
        for flavor in ('Direct', 'Play'):
            self.report(flavor, XML)

    def report(self, flavor, xml, name=None, when='2027-01-02T08:01:00+03:00'):
        from datetime import datetime
        stamp = datetime.fromisoformat(when).timestamp()
        path = self.put(f'app/build/test-results/test{flavor}ReleaseUnitTest/TEST-{name or SUITE}.xml', xml)
        os.utime(path, (stamp, stamp))

    def check_group(self, build=0):
        return gate.jvm(self.root, self.plan, self.before, START, END, build)

    def test_green_sorted_names_and_duplicate_multiplicity(self):
        result = self.check_group()
        self.assertTrue(result['ok'], result)
        self.assertEqual(result['Play']['cases'], 2)
        self.assertEqual(result['Direct']['by_id']['VER-0001'], 2)
        self.plan['suites'][SUITE]['cases'] = ['a', 'a']
        self.before = gate.stamp(self.root, self.plan)
        self.assertFalse(self.check_group()['ok'])
        for flavor in ('Direct', 'Play'):
            self.report(flavor, XML.replace('name="b"', 'name="a"'))
        self.assertTrue(self.check_group()['ok'])

    def test_source_mode_derives_simple_kotlin_cases_before_reading_xml(self):
        self.plan['suites'][SUITE] = {'ids': ['VER-0001'], 'from': TEST}
        kotlin = ('package com.qusay.netiscontroller\nclass ExampleTest {\n'
                  '  @Test fun a() {}\n  @Test\n  fun `b`() = runTest {}\n}\n')
        self.put(TEST, kotlin)
        self.before = gate.stamp(self.root, self.plan)
        self.assertTrue(self.check_group()['ok'])
        self.report('Play', XML.replace('name="a"', 'name="c"'))
        self.assertFalse(self.check_group()['Play']['ok'])
        for text in [kotlin.replace('fun a()', 'fun a(param: Int)'), kotlin.replace('class ExampleTest', 'class Wrong'),
                     kotlin.replace('@Test fun a()', '@Test @Ignore fun a()'), '']:
            self.put(TEST, text)
            with self.assertRaises(ValueError):
                gate.stamp(self.root, self.plan)

    def test_unlisted_case_source_fails_without_file_access(self):
        self.plan['suites'][SUITE] = {'ids': ['VER-0001'], 'from': '../outside.kt'}
        with self.assertRaises(ValueError):
            gate.stamp(self.root, self.plan)

    def test_failures_do_not_hide_other_flavor_or_echo_log_text(self):
        for change in ['<failure>fixture-body</failure>', '<error/>', '<skipped/>']:
            self.report('Direct', XML.replace('name="b"/>', f'name="b">{change}</testcase>'))
            result = self.check_group()
            self.assertFalse(result['ok'])
            self.assertTrue(result['Play']['ok'])
            self.assertNotIn('fixture-body', json.dumps(result))
        self.report('Play', XML.replace('errors="0"', 'errors="1"'))
        result = self.check_group()
        self.assertFalse(result['Direct']['ok'] or result['Play']['ok'])

    def test_bad_xml_counters_names_and_unsafe_documents(self):
        for xml in ['broken', '<!DOCTYPE testsuite>' + XML, XML.replace('tests="2"', 'tests="1"'),
                    XML.replace(' errors="0"', ''), XML.replace('name="b"', 'name="a"'),
                    XML.replace('classname="com.', 'classname="wrong.'), XML.replace('ExampleTest', 'OtherTest')]:
            self.report('Play', xml)
            result = self.check_group()
            self.assertFalse(result['Play']['ok'], result)
            self.assertTrue(result['Direct']['ok'])

    def test_consistent_red_xml_preserves_counts_without_exposing_payloads(self):
        red = XML.replace('failures="0"', 'failures="1"').replace('name="b"/>',
                  'name="b"><failure>payload</failure></testcase>')
        self.report('Direct', red)
        result = self.check_group(build=1)
        self.assertFalse(result['Direct']['ok'])
        self.assertEqual(result['Direct']['suites'][SUITE]['nodes'], [2, 1, 0, 0])
        self.assertEqual(result['Direct']['by_id'], {})
        self.assertNotIn('payload', json.dumps(result))

    def test_extra_missing_and_stale_reports(self):
        for time in ('2027-01-02T07:59:59+03:00', '2027-01-02T08:06:00+03:00'):
            self.report('Play', XML, when=time)
            self.assertFalse(self.check_group()['Play']['ok'])
        self.report('Direct', XML, name='duplicate')
        self.assertFalse(self.check_group()['Direct']['ok'])
        self.plan['suites'][SUITE + '2'] = {'ids': ['RPR-0001'], 'cases': ['extra']}
        self.before = gate.stamp(self.root, self.plan)
        self.assertFalse(self.check_group()['ok'])

    def test_inputs_and_nonzero_build_are_separate_gates(self):
        failed = self.check_group(build=1)
        self.assertTrue(failed['Direct']['ok'] and failed['Play']['ok'])
        self.assertFalse(failed['ok'])
        self.put(SOURCE, 'changed')
        self.assertFalse(self.check_group()['ok'])
        with self.assertRaises(ValueError):
            gate.jvm(self.root, self.plan, self.before, END, START, 0)

    def test_missing_input_preserves_both_xml_verdicts_without_a_pass(self):
        self.plan['inputs'].append(SOURCE.replace('Example.kt', 'Absent.kt'))
        result = self.check_group()
        self.assertFalse(result['ok'] or result['input_stable'])
        self.assertTrue(result['Direct']['ok'] and result['Play']['ok'])

    def test_plan_rejects_ambiguous_or_out_of_scope_inputs(self):
        for path in ['../x.kt', 'C:/x.kt', 'app/src/main/../data.kt', 'app/src/main/java/foo.kt:stream',
                     'app/src/main/java/com/qusay/netiscontroller/../../bad.kt', 'config.ini']:
            with self.assertRaises(ValueError):
                gate.stamp(self.root, {**self.plan, 'inputs': [SOURCE, TEST, path]})
        with self.assertRaises(ValueError):
            gate.parse_plan('{"suites":{},"suites":{}}')
        for field in ('ids', 'cases'):
            with self.assertRaises(ValueError):
                gate.stamp(self.root, {**self.plan, 'suites': {SUITE: {'ids': ['VER-0001'], 'cases': ['a'], field: []}}})
