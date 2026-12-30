import copy
import hashlib
from pathlib import Path
import tempfile
import unittest

import evidence_gate as gate
import check_test_reports as reports


class EvidenceTest(unittest.TestCase):
    def setUp(self):
        self.head = "a"*40
        self.base = "b"*40
        self.blob = "c"*40
        self.policy = {"pr":7,"head":self.head,"base":self.base,"files":{"doc.md":hashlib.sha256(b"text").hexdigest()}}
        repo = {"full_name":gate.REPO}
        self.pr = {"number":7,"state":"open","draft":False,"merged":False,
                   "head":{"sha":self.head,"repo":repo,"ref":"topic"},
                   "base":{"sha":self.base,"repo":repo,"ref":"main"},"changed_files":1}
        self.files = [{"filename":"doc.md","status":"added","sha":self.blob}]
        self.runs = []
        self.pages = {"pulls/7":self.pr,"pulls/7/files?per_page=100":self.files,
                      "git/ref/heads/main":{"object":{"sha":self.base}},
                      f"actions/runs?head_sha={self.head}&event=pull_request&per_page=100":
                      {"total_count":len(gate.REQUIRED),"workflow_runs":self.runs}}
        for i, (name, jobs) in enumerate(gate.REQUIRED.items(),1):
            self.runs.append(dict(id=i,path=".github/workflows/"+name,head_sha=self.head,head_branch="topic",
                                  pull_requests=[{"number":7,"head":{"sha":self.head},"base":{"sha":self.base}}],
                                  event="pull_request",head_repository=repo,repository=repo,status="completed",
                                  conclusion="success",run_attempt=1))
            rows = [dict(id=10*i+j,run_id=i,run_attempt=1,name=n,head_sha=self.head,status="completed",
                         conclusion="success",steps=[dict(name=s,status="completed",conclusion="success") for s in steps])
                    for j,(n,steps) in enumerate(jobs.items())]
            self.pages[f"actions/runs/{i}/jobs?per_page=100"] = {"total_count":len(rows),"jobs":rows}
        self.jobs = self.pages["actions/runs/1/jobs?per_page=100"]["jobs"]

    def check(self, get=None):
        def git(*args):
            if args == ("rev-parse","--verify",self.head+"^{commit}"):
                return self.head.encode()
            if args[0] == "ls-tree":
                return getattr(self, "entry", b"100644 blob abc")
            self.assertEqual(args[-1],self.head+":doc.md")
            return self.blob.encode() if args[0]=="rev-parse" else b"text"
        return gate.qualify(self.policy,get or self.pages.__getitem__,git)

    def test_complete(self):
        self.assertEqual(self.head,self.check()["head"])

    def test_pr_must_remain_open_and_ready(self):
        for key,value in (("number",8),("state","closed"),("draft",True),("merged",True)):
            with self.subTest(key=key):
                def get(path):
                    result=copy.deepcopy(self.pages[path])
                    if path=="pulls/7":
                        self.pr[key]=value
                    return result
                old=self.pr[key]
                try:
                    with self.assertRaises(gate.Blocked):
                        self.check(get)
                finally:
                    self.pr[key]=old

    def test_ci_must_refer_to_reviewed_base(self):
        self.runs[0]["pull_requests"][0]["base"]["sha"]="d"*40
        with self.assertRaises(gate.Blocked):
            self.check()

    def test_open_pr_with_obsolete_base(self):
        self.pages["git/ref/heads/main"]["object"]["sha"]="d"*40
        with self.assertRaises(gate.Blocked):
            self.check()

    def test_changing_run_attempt_between_reads_is_blocked(self):
        def get(path):
            result=copy.deepcopy(self.pages[path])
            if path.startswith("actions/runs?"):
                self.runs[0]["run_attempt"]+=1
            return result
        with self.assertRaises(gate.Blocked):
            self.check(get)

    def test_stale_and_forged(self):
        for record,key,value in [(self.pr["head"],"sha",self.base),(self.runs[0],"head_sha",self.base),
                                 (self.jobs[0],"head_sha",self.base),(self.jobs[0],"run_attempt",2),
                                 (self.files[0],"sha",self.base),(self.files[0],"filename","other.md"),
                                 (self.policy["files"],"doc.md","0"*64),(self.jobs[0]["steps"][0],"conclusion","skipped")]:
            with self.subTest(key=key):
                old=record[key]
                record[key]=value
                with self.assertRaises(gate.Blocked):
                    self.check()
                record[key]=old

    def test_untrusted_references(self):
        with self.assertRaises(gate.Blocked):
            gate.unique_object([("head",self.head),("head",self.base)])
        self.entry = b"120000 blob abc"
        with self.assertRaises(gate.Blocked):
            self.check()
        del self.entry
        self.runs[0]["pull_requests"][0]["number"] = 8
        with self.assertRaises(gate.Blocked):
            self.check()

    def test_truncation(self):
        self.jobs.pop()
        with self.assertRaises(gate.Blocked):
            self.check()

    def test_head_changed_during_check(self):
        def get(path):
            result=copy.deepcopy(self.pages[path])
            if path=="pulls/7":
                self.pr["head"]["sha"]=self.base
            return result
        with self.assertRaises(gate.Blocked):
            self.check(get)


class ReportTest(unittest.TestCase):
    def test_xml_requires_actual_complete_passing_cases(self):
        with tempfile.TemporaryDirectory() as folder:
            name=reports.PREFIX+"Example"
            file=Path(folder)/f"TEST-{name}.xml"
            def verify():
                return reports.verify(Path(folder),{"Example":1})
            xml=(f'<testsuite name="{name}" tests="1" skipped="0" errors="0" failures="0">'
                 f'<testcase classname="{name}" name="one"></testcase></testsuite>')
            with self.assertRaises(ValueError):
                verify()
            file.write_text(xml)
            self.assertEqual(1,verify()[0])
            duplicate=xml.replace('tests="1"','tests="2"').replace('</testsuite>',
                f'<testcase classname="{name}" name="one"/></testsuite>')
            for invalid in [duplicate,xml.replace('tests="1"','tests="2"'),xml.replace('errors="0"',''),
                            xml.replace('skipped="0"','skipped="1"'),xml.replace('</testcase>','<skipped/></testcase>'),
                            xml.replace('</testcase>','<failure/></testcase>')]:
                file.write_text(invalid)
                with self.assertRaises(ValueError):
                    verify()


if __name__=="__main__":
    unittest.main()
