#!/usr/bin/env node
/**
 * 院点启动前：校验 git 分支是否匹配；不对则交互引导切换。
 * - 红旗 / 国基 → legacy-hq-gj
 * - 博德 → main
 * 有未提交改动时让选：暂存(stash) / 提交(commit) / 取消。
 *
 * 非 TTY（部分 Cursor「NPM 脚本」面板）无法问答：直接失败并提示改到集成终端跑。
 * 跳过：ZXPLAT_SKIP_BRANCH_GUIDE=1
 * 打包机：WHALEOPS_PACK=1 / CI=true 时只硬校验、不交互。
 */
import { spawnSync } from 'node:child_process';
import { createInterface } from 'node:readline/promises';
import { stdin as input, stdout as output } from 'node:process';

/** 必须走冻结线的院点 */
export const LEGACY_BRANCH_PROJECTS = new Set([
  'H22010402403', // 红旗
  'H22010202493', // 国基
]);

/** 必须走 main 产品线的院点 */
export const MAIN_BRANCH_PROJECTS = new Set([
  'H15050200021', // 通辽博德
]);

export const LEGACY_GIT_BRANCH = 'legacy-hq-gj';
export const MAIN_GIT_BRANCH = 'main';

/**
 * @param {string} projectId
 * @returns {{ target: string, label: string } | null}
 */
function resolveRequiredBranch(projectId) {
  if (LEGACY_BRANCH_PROJECTS.has(projectId)) {
    return { target: LEGACY_GIT_BRANCH, label: '红旗/国基' };
  }
  if (MAIN_BRANCH_PROJECTS.has(projectId)) {
    return { target: MAIN_GIT_BRANCH, label: '博德' };
  }
  return null;
}

function git(cwd, args, opts = {}) {
  return spawnSync('git', args, {
    cwd,
    encoding: 'utf8',
    stdio: opts.inherit ? 'inherit' : ['ignore', 'pipe', 'pipe'],
    ...opts,
  });
}

function gitOk(result) {
  return result.status === 0;
}

function currentBranch(cwd) {
  const r = git(cwd, ['rev-parse', '--abbrev-ref', 'HEAD']);
  if (!gitOk(r)) {
    return '';
  }
  return String(r.stdout ?? '').trim();
}

function isWorkingTreeDirty(cwd) {
  const r = git(cwd, ['status', '--porcelain']);
  if (!gitOk(r)) {
    return true;
  }
  return String(r.stdout ?? '').trim().length > 0;
}

function branchExistsLocal(cwd, branch) {
  const r = git(cwd, ['show-ref', '--verify', '--quiet', `refs/heads/${branch}`]);
  return gitOk(r);
}

function branchExistsRemote(cwd, branch) {
  const r = git(cwd, [
    'show-ref',
    '--verify',
    '--quiet',
    `refs/remotes/origin/${branch}`,
  ]);
  return gitOk(r);
}

async function ask(rl, question) {
  const answer = await rl.question(question);
  return String(answer ?? '').trim();
}

async function askYesNo(rl, question, defaultYes = true) {
  const hint = defaultYes ? 'Y/n' : 'y/N';
  const raw = await ask(rl, `${question} [${hint}] `);
  if (!raw) {
    return defaultYes;
  }
  const lower = raw.toLowerCase();
  if (['y', 'yes', '是'].includes(lower)) {
    return true;
  }
  if (['n', 'no', '否'].includes(lower)) {
    return false;
  }
  return defaultYes;
}

function failNonInteractive(current, target, label) {
  console.error('');
  console.error(
    `[zxplat-branch] 当前分支是「${current || '(未知)'}」，${label}须在「${target}」。`,
  );
  console.error(
    '[zxplat-branch] 当前环境无法交互问答（常见于 Cursor 左下角 NPM 脚本面板）。',
  );
  console.error('[zxplat-branch] 请任选其一：');
  console.error(`  1) 集成终端手动：git checkout ${target}`);
  console.error('  2) 在集成终端再跑同一条 pnpm / npm 脚本（可弹出切换引导）');
  console.error('  3) 确认分支无误后临时跳过：$env:ZXPLAT_SKIP_BRANCH_GUIDE=\"1\"');
  console.error('');
  process.exit(1);
}

function failPackWrongBranch(current, target, label) {
  console.error(
    `[zxplat-branch] 打包/CI：当前「${current || '(未知)'}」，${label}必须「${target}」。`,
  );
  process.exit(1);
}

function checkoutBranch(cwd, target) {
  if (branchExistsLocal(cwd, target)) {
    const r = git(cwd, ['checkout', target], { inherit: true });
    if (!gitOk(r)) {
      console.error(`[zxplat-branch] git checkout ${target} 失败`);
      process.exit(r.status ?? 1);
    }
    return;
  }
  if (branchExistsRemote(cwd, target)) {
    const r = git(cwd, ['checkout', '-b', target, `origin/${target}`], {
      inherit: true,
    });
    if (!gitOk(r)) {
      console.error(
        `[zxplat-branch] 本地无 ${target}，从 origin/${target} 创建失败`,
      );
      process.exit(r.status ?? 1);
    }
    return;
  }
  console.error(
    `[zxplat-branch] 找不到分支 ${target}（本地/origin 皆无）。请先 fetch 或重建目标分支。`,
  );
  process.exit(1);
}

async function handleDirtyTree(rl, cwd, target) {
  console.log('');
  console.log('[zxplat-branch] 工作区有未提交改动，切换前请选择：');
  console.log('  1) 暂存 (git stash -u)');
  console.log('  2) 提交 (git add -A && git commit)');
  console.log('  3) 取消');
  const choice = await ask(rl, '请输入 1 / 2 / 3： ');

  if (
    choice === '3' ||
    choice === '' ||
    ['n', 'no', '否', 'cancel', 'q'].includes(choice.toLowerCase())
  ) {
    console.error('[zxplat-branch] 已取消，未切换分支。');
    process.exit(1);
  }

  if (choice === '1' || choice.toLowerCase() === 's' || choice.toLowerCase() === 'stash') {
    const msg = `auto-stash before checkout ${target} @ ${new Date().toISOString()}`;
    const r = git(cwd, ['stash', 'push', '-u', '-m', msg], { inherit: true });
    if (!gitOk(r)) {
      console.error('[zxplat-branch] stash 失败，已中止。');
      process.exit(r.status ?? 1);
    }
    console.log(`[zxplat-branch] 已 stash。切回原分支后可用：git stash pop`);
    return;
  }

  if (choice === '2' || choice.toLowerCase() === 'commit') {
    const defaultMsg = `chore: WIP before checkout ${target}`;
    const msgRaw = await ask(rl, `提交说明（回车用默认「${defaultMsg}」）： `);
    const message = msgRaw || defaultMsg;
    const add = git(cwd, ['add', '-A'], { inherit: true });
    if (!gitOk(add)) {
      console.error('[zxplat-branch] git add 失败，已中止。');
      process.exit(add.status ?? 1);
    }
    const commit = git(cwd, ['commit', '-m', message], { inherit: true });
    if (!gitOk(commit)) {
      console.error(
        '[zxplat-branch] git commit 失败（可能被 hook 拦截或无改动），已中止。',
      );
      process.exit(commit.status ?? 1);
    }
    console.log('[zxplat-branch] 已提交到当前分支，再切换。');
    return;
  }

  console.error('[zxplat-branch] 无效选项，已取消。');
  process.exit(1);
}

/**
 * 院点 ↔ 分支引导（红旗/国基→legacy，博德→main）。
 * @param {string} projectId 院点编码
 * @param {string} cwd 仓库根（zxplat-ui）
 */
export async function ensureProjectBranchGuide(projectId, cwd) {
  const required = resolveRequiredBranch(projectId);
  if (!required) {
    return;
  }
  if (String(process.env.ZXPLAT_SKIP_BRANCH_GUIDE ?? '').trim() === '1') {
    console.log('[zxplat-branch] ZXPLAT_SKIP_BRANCH_GUIDE=1，跳过分支引导');
    return;
  }

  const { target, label } = required;
  const current = currentBranch(cwd);
  if (current === target) {
    console.log(`[zxplat-branch] 已在 ${target}（${label}）`);
    return;
  }

  const packMode =
    String(process.env.WHALEOPS_PACK ?? '').trim() === '1' ||
    String(process.env.CI ?? '').trim() === 'true';

  if (packMode) {
    failPackWrongBranch(current, target, label);
  }

  const canPrompt = Boolean(input.isTTY && output.isTTY);
  if (!canPrompt) {
    failNonInteractive(current, target, label);
  }

  const rl = createInterface({ input, output });
  try {
    console.log('');
    console.log(
      `[zxplat-branch] ${label}请在「${target}」开发；当前是「${current || '(未知)'}」。`,
    );
    const ok = await askYesNo(rl, `是否切换到 ${target}？`, true);
    if (!ok) {
      console.error('[zxplat-branch] 未切换，已中止启动。');
      process.exit(1);
    }

    if (isWorkingTreeDirty(cwd)) {
      await handleDirtyTree(rl, cwd, target);
    }

    checkoutBranch(cwd, target);
    const after = currentBranch(cwd);
    if (after !== target) {
      console.error(`[zxplat-branch] 切换后仍是「${after}」，已中止。`);
      process.exit(1);
    }
    console.log(`[zxplat-branch] 已切换到 ${target}，继续启动…`);
    console.log('');
  } finally {
    rl.close();
  }
}

/** @deprecated 使用 ensureProjectBranchGuide */
export async function ensureLegacyBranchGuide(projectId, cwd) {
  return ensureProjectBranchGuide(projectId, cwd);
}
