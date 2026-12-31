#!/usr/bin/env python3
"""FX: python3 tools/fx/sync.py [check|plan|prepare]. Never pushes."""
import subprocess as sp, sys, os, json, re
from pathlib import Path
root = Path(__file__).resolve().parents[2]
os.chdir(root)
repo, main, evo = ('Zhongzhou-Goose', 'Zhongzhou-Goose', 'Zhongzhou-Goose-fx-evo')
app = repo == 'Zhongzhou-Goose'

def git(*args, at=root):
    return sp.check_output(['git', *args], cwd=at, text=True).strip()

def need(ok, msg):
    if not ok:
        raise SystemExit('停止：' + msg)

def ancestor(a,b):
    need(sp.run(['git','merge-base','--is-ancestor',a,b]).returncode == 0,
         f'{a} 不是 {b} 的祖先，可能有历史重写或浅克隆；禁止自动覆盖。')

def inspect():
    def text(p): return Path(p).read_text(encoding='utf8')
    def data(p): return json.loads(text(p))
    def contains(p,*values):
        for v in values: need(v in text(p), f'{p} 缺少 {v}')
    contains('AGENTS.md','FX_CUSTOMIZATIONS.md')
    contains('FX_CUSTOMIZATIONS.md',evo)
    if app:
        src='app/src/main/java/org/fcitx/fcitx5/android/'
        ident='io.github.sandyyur.zhongzhougoose.fx'
        contains('app/build.gradle.kts',ident,'"UPDATE_CHECKS_ENABLED", "false"')
        need(data('tools/signing/release-signing.json')['application_id']==ident,'签名身份不一致')
        contains('.github/workflows/ci.yml',evo,'sevengod007/Zhongzhou-Goose','refs/heads/Zhongzhou-Goose-fx-base')
        contains(src+'utils/Const.kt','github.com/sevengod007/Zhongzhou-Goose')
        contains(src+'ui/main/AboutFragment.kt','ic_brand_penguin','UPDATE_CHECKS_ENABLED')
        need(Path('app/src/main/res/drawable-xxxhdpi/ic_brand_penguin.png').is_file(),'企鹅图标缺失')
        contains(src+'data/webdav/LayoutSnapshot.kt','fx-layouts-v1.json')
        contains(src+'ui/main/settings/behavior/webeditor/ImeWebEditorBridgeServer.kt','sevengod007.github.io/ZzG-see-me/')
        contains(src+'data/BundledPresets.kt','47140, 49224, 55012, 55681')
        contains(src+'core/DirectRimeBackend.kt','_single_first','setSingleFirstIfCurrent','RimeEngineSelection.Builtin')
        need(re.search(r'"candidate_single_first_enabled",\s*false',text(src+'data/prefs/AppPrefs.kt')),'全／字默认开关异常')
        lock=data('native/rime-sdk.lock.json')
        need(lock['repository']=='sevengod007/librime' and lock['asset']=='rime-android-sdk.zip' and re.fullmatch('[0-9a-f]{64}',lock['sha256']),'个人 SDK 锁异常')
        print('锁定 SDK:',lock['tag'],lock['librime_commit'])
    else:
        contains('src/rime/gear/script_translator.cc','xlit_reverse_ = ParseAlgebraReverseMapping','letter_input','StripTrailingDigits')
        contains('src/rime/engine.cc','_single_first','set_single_first')
        contains('src/rime/menu.cc','single_first_')
        contains('test/CMakeLists.txt','menu_single_first_test.cc')
        contains('.github/workflows/android-sdk.yml','[fx-evo]','host_tests','rime-android-sdk')
        lock=data('downstream/android/sources.lock.json')
        need(lock['platform']==30,'Android API 改变')
        base=data('downstream/manifest.json')['upstream_commit']
        print('需人工确认官方来源与实际重放基线一致:',base)
    need(lock['abis']==['arm64-v8a','x86_64'],'ABI 变化')
    print('关键标记通过，不代表运行时测试或完整功能验收。')

def fetch(owner,branch):
    ref=f'refs/fx-sync/{owner}/{branch}'
    git('fetch','--no-tags','--no-recurse-submodules',f'https://github.com/{owner}/{repo}.git',
        f'+refs/heads/{branch}:{ref}')
    return git('rev-parse',ref)

def run():
    mode=sys.argv[1:] or ['check']
    need(mode in (['check'],['plan'],['prepare']),'仅支持 check / plan / prepare')
    inspect()
    if mode==['check']: return
    need(git('branch','--show-current')==evo and not git('status','--porcelain'),'请从干净的个人 EVO 分支启动')
    for flag in ['rebase-merge','rebase-apply','MERGE_HEAD','CHERRY_PICK_HEAD','REVERT_HEAD','sequencer']:
        need(not Path(git('rev-parse','--git-path',flag)).exists(),'有未完成的 Git 操作')
    old=fetch('sevengod007',evo)
    own=fetch('sevengod007',main)
    up=fetch('SandyYuR',main)
    print('个人 EVO:',old,'个人主线:',own,'上游:',up,flush=True)
    need(git('rev-parse','HEAD')==old,'本地与远端 EVO 非同一提交，请先核对')
    # Only the contiguous, linear FX suffix is personal. An upstream history
    # rewrite must not turn older downstream commits into replay candidates.
    tip=old
    while re.match(r'FX-\d+ ', git('show','-s','--format=%s',tip)):
        parents=git('show','-s','--format=%P',tip).split()
        need(len(parents)==1,'个人补丁含 merge 或根提交，先核查')
        tip=parents[0]
    base=tip
    commits=git('log','--reverse','--format=%s',base+'..'+old).splitlines()
    need(not git('rev-list','--merges',base+'..'+old) and commits and all(re.match(r'FX-\d+ ',x) for x in commits),'个人提交非规范线性栈，先人工核查')
    print('个人补丁旧基线:',base, '目标上游:',up)
    if sp.run(['git','merge-base','--is-ancestor',own,up]).returncode:
        print('镜像历史分叉：按既有授权严格对齐上游；只重放 FX 后缀，不搬运旧下游提交。')
    print('\n'.join(commits))
    print('个人与上游均改动的路径（需人工复核）:')
    def paths(tip): return set(git('diff','--name-only',base,tip).splitlines())
    print('\n'.join(sorted(paths(up)&paths(old))) or '无')
    if mode==['plan'] or base==up: return
    branch='review/fx-'+old[:10]+'-'+up[:10]
    out=root.parent/(repo+'-'+branch.split('/')[1])
    need(not out.exists(),'审阅目录已存在，不覆盖')
    print('仅在审阅工作区变基:',out,branch,flush=True)
    git('worktree','add','-b',branch,str(out),old)
    sp.run(['git','rebase','--no-fork-point','--no-autostash','--no-update-refs','--reapply-cherry-picks','--empty=stop','--onto',up,base],cwd=out,check=True)
    new=git('rev-parse','HEAD',at=out)
    ancestor(up,new)
    print(git('range-diff','--no-color',base+'..'+old,up+'..'+new))
    need(commits==git('log','--reverse','--format=%s',up+'..'+new).splitlines(),'个人提交序列变化，请复核')
    sp.run([sys.executable,'tools/fx/sync.py','check'],cwd=out,check=True)
    print('仅生成本地候选:',new,'未推送。')

if __name__=='__main__': run()
