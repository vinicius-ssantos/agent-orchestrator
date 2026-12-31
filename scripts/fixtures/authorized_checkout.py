"""AO-12. Checkout destacado, sem escrever no Git de origem nem herdar credenciais."""
import hashlib
import os
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory

REPO = "vinicius-ssantos/agent-orchestrator"
FILE = "README.md"


class Refused(Exception):
    pass


def require(condition):
    if not condition:
        raise Refused()


def checkout(source, sha):
    require(re.fullmatch("[a-f0-9]{40}", sha))
    with TemporaryDirectory(prefix="ao-checkout-") as tmp:
        root = Path(tmp).resolve()
        hooks = root / "empty-hooks"
        hooks.mkdir()
        env = {k: os.environ[k] for k in ("PATH", "SystemRoot") if k in os.environ}
        env.update(HOME=str(root), GIT_CONFIG_NOSYSTEM="1", GIT_CONFIG_GLOBAL=os.devnull,
                   GIT_TERMINAL_PROMPT="0", GIT_ALLOW_PROTOCOL="", GIT_NO_LAZY_FETCH="1",
                   GIT_OPTIONAL_LOCKS="0")

        def git(directory, *args, data=b""):
            return subprocess.run(
                ["git", "--no-replace-objects", "-c", f"core.hooksPath={hooks}",
                 "-c", "core.fsmonitor=false", "-c", "core.autocrlf=false", *args],
                cwd=directory, env=env, input=data, stdout=subprocess.PIPE,
                stderr=subprocess.DEVNULL, check=True, timeout=10).stdout

        # A origem só fornece objetos. Configuração, índice, hooks e remotos ficam fora.
        require(git(source, "rev-parse", "--verify", "HEAD").strip() == sha.encode())
        entry = git(source, "ls-tree", "-z", sha, "--", FILE)
        match = re.fullmatch(rb"100644 blob ([0-9a-f]{40})\tREADME\.md\0", entry)
        require(match)
        blob = match[1].decode("ascii")
        tree = git(source, "rev-parse", "--verify", sha+"^{tree}").decode("ascii").strip()
        require(re.fullmatch("[a-f0-9]{40}", tree))
        bare = root / "objects.git"
        work = root / "work"
        git(root, "init", "--bare", "--template=", str(bare))

        def transfer(kind, oid, limit):
            size = int(git(source, "cat-file", "-s", oid))
            require(0 < size <= limit)
            content = git(source, "cat-file", kind, oid)
            require(len(content) == size)
            written = git(bare, "hash-object", "-t", kind, "-w", "--stdin", data=content)
            require(written.strip() == oid.encode())
            return content

        transfer("commit", sha, 65536)
        transfer("tree", tree, 262144)
        expected = transfer("blob", blob, 32768)

        # O índice nasce vazio. O checkout só consegue materializar o objeto permitido.
        git(bare, "worktree", "add", "--detach", "--no-checkout", str(work), sha)
        git(work, "update-index", "--add", "--cacheinfo", "100644", blob, FILE)
        git(work, "checkout", "--", FILE)
        require(git(work, "rev-parse", "--verify", "HEAD").strip() == sha.encode())
        require((work / ".git").is_file() and git(work, "ls-files", "-z") == b"README.md\0")
        require({p.name for p in work.iterdir()} == {FILE, ".git"})
        target = work / FILE
        require(target.is_file() and not target.is_symlink() and target.resolve() == target)
        payload = target.read_bytes()
        require(payload == expected)
        require(git(source, "rev-parse", "--verify", "HEAD").strip() == sha.encode())
    require(not root.exists())
    return payload


if __name__ == "__main__":
    try:
        require(os.getenv("GITHUB_REPOSITORY") == REPO)
        expected = os.getenv("GITHUB_SHA", "")
        result = checkout(Path.cwd(), expected)
    except (Refused, subprocess.SubprocessError, ValueError, OSError):
        sys.exit("BLOCKED: falha no checkout restrito ou no cleanup")
    print(f"AO_WORKTREE_PASS sha={expected} README.sha256={hashlib.sha256(result).hexdigest()} cleanup=ok",
          file=sys.stderr)
    sys.stdout.buffer.write(result)
