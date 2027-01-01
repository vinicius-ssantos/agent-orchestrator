import os
import subprocess
import tempfile
import unittest

import closure_gate as gate
from evidence_gate import REPO, REQUIRED, Blocked


class ClosureTest(unittest.TestCase):
    def setUp(self):
        self.main = "a" * 40
        self.merge = "b" * 40
        self.tasks = "- [x] AO-10 #10: aceite\n- [x] Validar e integrar.\n"
        self.issue = {"title": "AO-10: porta"}
        self.pr = {"number": 7, "merged": True, "merge_commit_sha": self.merge,
                   "base": {"ref": "main", "repo": {"full_name": REPO}}}
        self.compare = {"status": "ahead"}
        self.ref = {"object": {"sha": self.main}}
        self.runs = []
        self.pages = {"git/ref/heads/main": self.ref, "issues/10": self.issue, "pulls/7": self.pr,
                      f"compare/{self.merge}...{self.main}": self.compare,
                      f"actions/runs?head_sha={self.main}&event=push&per_page=100":
                          {"total_count": len(REQUIRED), "workflow_runs": self.runs}}
        for i, (name, jobs) in enumerate(REQUIRED.items(), 1):
            self.runs.append(dict(id=i, path=".github/workflows/" + name, head_sha=self.main, head_branch="main",
                                  status="completed", conclusion="success", run_attempt=1))
            rows = [dict(id=10 * i + j, run_id=i, run_attempt=1, name=n, head_sha=self.main, status="completed",
                         conclusion="success",
                         steps=[dict(name=s, status="completed", conclusion="success") for s in steps])
                    for j, (n, steps) in enumerate(jobs.items())]
            self.pages[f"actions/runs/{i}/jobs?per_page=100"] = {"total_count": len(rows), "jobs": rows}

    def read(self, *args):
        if args != ("cat-file", "blob", f"{self.main}:openspec/changes/define-x/tasks.md"):
            raise subprocess.CalledProcessError(128, "git")
        return self.tasks.encode()

    def check(self, change="define-x", pulls=(7,), get=None):
        return gate.qualify(change, list(pulls), get or self.pages.__getitem__, self.read)

    def blocked(self, reason, **kwargs):
        with self.assertRaisesRegex(Blocked, reason):
            self.check(**kwargs)

    def test_complete_change_is_accepted(self):
        result = self.check()
        self.assertEqual(("GO", self.main, [10]), (result["verdict"], result["sha"], result["issues"]))

    def test_incomplete_change(self):
        self.tasks += "- [ ] AO-11 #11: falta\n"
        self.blocked("incompleta")
        self.tasks = "sem tarefas\n"
        self.blocked("incompleta")

    def test_stale_ci(self):
        self.runs[0]["head_sha"] = "c" * 40
        self.blocked("CI antigo")

    def test_missing_or_failed_workflow(self):
        self.runs[0]["conclusion"] = "failure"
        self.blocked("sem sucesso")
        del self.runs[0]
        self.pages[f"actions/runs?head_sha={self.main}&event=push&per_page=100"]["total_count"] -= 1
        self.blocked("ausente")

    def test_missing_merge(self):
        self.blocked("merge ausente", pulls=())
        self.pr["merged"] = False
        self.blocked("merge ausente")
        self.pr["merged"] = True
        self.compare["status"] = "diverged"
        self.blocked("fora da main")

    def test_invalid_references(self):
        self.blocked("nome de change", change="../archive")
        self.blocked("change ausente", change="define-y")
        self.issue["title"] = "AO-11: outra"
        self.blocked("issue inválida")
        self.issue["title"] = "AO-10: porta"
        self.issue["pull_request"] = {}
        self.blocked("issue inválida")

    def test_main_moving_during_the_check(self):
        calls = []

        def get(path):
            if path == "git/ref/heads/main":
                calls.append(path)
                if len(calls) > 1:
                    return {"object": {"sha": "d" * 40}}
            return self.pages[path]

        self.blocked("avançou", get=get)


class StatusLineTest(unittest.TestCase):
    def test_only_a_go_produces_a_roadmap_line(self):
        result = {"verdict": "GO", "change": "c", "sha": "a" * 40, "merges": {7: "b"}, "issues": [3], "checks": {}}
        self.assertIn("PR #7", gate.status_line(result))
        with self.assertRaises(gate.Blocked):
            gate.status_line(dict(result, verdict="BLOCKED"))

    def test_the_line_is_appended_once(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "STATUS.md")
            with open(path, "w", encoding="utf-8") as target:
                target.write("# Estado")
            self.assertTrue(gate.record(path, "- linha"))
            self.assertFalse(gate.record(path, "- linha"))
            with open(path, encoding="utf-8") as source:
                self.assertEqual(source.read(), "# Estado\n- linha\n")


if __name__ == "__main__":
    unittest.main()
