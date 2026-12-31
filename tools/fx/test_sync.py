"""Offline regression for replay selection after upstream history rewrites."""
import contextlib
import importlib.util
import io
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch


class ReplayPlanTest(unittest.TestCase):
    def test_only_contiguous_fx_suffix_is_replayed_after_rewrite(self):
        source = Path(__file__).with_name('sync.py')
        saved = Path.cwd()
        spec = importlib.util.spec_from_file_location('fx_sync_tested', source)
        mod = importlib.util.module_from_spec(spec)
        try:
            spec.loader.exec_module(mod)
            with tempfile.TemporaryDirectory() as directory:
                root = Path(directory)
                def git(*args, **kwargs):
                    return subprocess.check_output(['git', *args], cwd=root, text=True).strip()
                git('init', '-b', 'initial')
                git('config', 'user.name', 'Replay test')
                git('config', 'user.email', 'test@example.invalid')
                def commit(subject):
                    (root / 'sample').write_text(subject)
                    git('add', 'sample')
                    git('commit', '-m', subject)
                    return git('rev-parse', 'HEAD')
                common = commit('common')
                oldbase = commit('old downstream, not a personal patch')
                commit('FX-01 first personal patch')
                old = commit('FX-02 second personal patch')
                git('checkout', '-b', 'rewritten-upstream', common)
                up = commit('new upstream history')
                git('checkout', '-b', mod.evo, old)
                os.chdir(root)
                def fetch(owner, branch):
                    if owner == 'SandyYuR':
                        return up
                    return old if branch == mod.evo else oldbase
                output = io.StringIO()
                with patch.object(mod, 'git', git), patch.object(mod, 'inspect'), patch.object(mod, 'fetch', fetch), patch.object(sys, 'argv', ['sync.py', 'plan']), contextlib.redirect_stdout(output):
                    mod.run()
                text = output.getvalue()
                self.assertIn('个人补丁旧基线: ' + oldbase, text)
                self.assertIn('FX-01 first personal patch\nFX-02 second personal patch', text)
                self.assertNotIn('old downstream, not a personal patch', text)
                self.assertIn('只重放 FX 后缀', text)
                self.assertEqual(old, git('rev-parse', 'HEAD'))
                self.assertFalse(git('status', '--porcelain'))
                self.assertEqual(1, len(git('worktree', 'list').splitlines()))
        finally:
            os.chdir(saved)


if __name__ == '__main__':
    unittest.main()
