const fs = require('node:fs');
const path = require('node:path');
const { spawn } = require('node:child_process');
const assert = require('node:assert/strict');
const mineflayer = require('mineflayer');

const dir = path.join(process.env.RUNNER_TEMP, 'hg-server');
fs.writeFileSync(path.join(dir, 'eula.txt'), 'eula=true\n');
fs.writeFileSync(path.join(dir, 'server.properties'), [
  'online-mode=false', 'enforce-secure-profile=false', 'server-ip=127.0.0.1',
  'spawn-protection=0', 'view-distance=3', 'simulation-distance=3',
  'level-type=minecraft:flat', 'generate-structures=false',
].join('\n'));
fs.writeFileSync(path.join(dir, 'plugins/HungerGames/config.yml'),
  'countdown-seconds: 5\nvote-seconds: 5\ntwist-seconds: 0\nsupply-drop-seconds: 0\n');
const server = spawn('java', ['-Xms512M', '-Xmx2G', '-jar', 'paper.jar', '--nogui'],
  { cwd: dir, stdio: ['pipe', 'pipe', 'pipe'] });
let log = '';
const bots = [];
function append(data) { log += data.toString(); process.stdout.write(data); }
server.stdout.on('data', append);
server.stderr.on('data', append);
server.on('error', err => console.error(err));
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
async function until(description, condition, timeout = 30000) {
  const end = Date.now() + timeout;
  while (Date.now() < end) {
    if (server.exitCode !== null) throw new Error(`Server exited: ${server.exitCode}\n${log}`);
    if (condition()) return;
    await sleep(100);
  }
  throw new Error(`Timed out waiting for ${description}\n${log.slice(-8000)}`);
}
function command(text) { server.stdin.write(text + '\n'); }
async function join(username) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', username, auth: 'offline', version: '1.21.11' });
  bots.push(bot);
  bot.messages = [];
  bot.on('messagestr', text => { bot.messages.push(text); console.log(`${username}: ${text}`); });
  bot.on('error', err => console.error(`${username} error:`, err));
  bot.on('kicked', reason => console.error(`${username} kicked:`, reason));
  await until(username + ' spawn', () => !!bot.entity, 60000);
  return bot;
}
async function message(bot, commandText, text) {
  const before = bot.messages.length;
  bot.chat(commandText);
  await until(`${commandText}: ${text}`, () => bot.messages.slice(before).some(s => s.includes(text)));
}
async function open(bot, cmd) {
  const opened = new Promise(resolve => bot.once('windowOpen', resolve));
  bot.chat(cmd);
  return Promise.race([opened, sleep(10000).then(() => { throw new Error(`No window for ${cmd}`); })]);
}
async function main() {
  await until('server startup', () => /Done \([0-9.]+s\)!/.test(log), 180000);
  assert.match(log, /Enabling HungerGames v1\.8/);
  const admin = await join('AdminTest');
  const player = await join('PlayerTest');
  command('op AdminTest');
  await until('operator grant', () => log.includes('Made AdminTest a server operator'));
  await message(player, '/customweapon give PlayerTest', 'Unknown or incomplete command');
  await message(admin, '/customweapon give Nobody', 'not found');
  await message(admin, '/customweapon give PlayerTest not_real', 'Choose vampire');
  await message(admin, '/customweapon give PlayerTest thor', 'Gave 1 legendary');
  await until('Thor axe delivery', () => player.inventory.items().some(i => i.name === 'diamond_axe'));
  command('clear PlayerTest');
  await message(admin, '/customweapon give PlayerTest', 'Gave 4 legendary');
  await until('all weapons delivery', () => {
    const names = player.inventory.items().map(i => i.name);
    return ['diamond_axe', 'diamond_sword', 'bow', 'diamond_boots'].every(n => names.includes(n));
  });
  let window = await open(player, '/recipe');
  assert.equal(window.inventoryStart, 27);
  player.closeWindow(window);
  window = await open(admin, '/hg gui');
  assert.equal(window.inventoryStart, 54);
  await admin.clickWindow(47, 0, 0);
  await until('settings saved', () =>
    fs.readFileSync(path.join(dir, 'plugins/HungerGames/config.yml'), 'utf8').includes('vote-seconds: 10'));
  await admin.clickWindow(47, 1, 0);
  admin.closeWindow(window);
  await message(admin, '/hg build 4', 'Arena center saved');
  admin.chat('/br start');
  await until('battle royale vote result', () => log.includes('Vote result: arena 4'), 30000);
  await sleep(8000);
  await message(admin, '/br stop', 'The game was stopped');
  assert.doesNotMatch(log, /Could not pass event|Exception in server tick loop|Error occurred while enabling HungerGames/);
  console.log('Paper integration checks passed');
}
main().catch(err => { console.error(err); process.exitCode = 1; }).finally(async () => {
  bots.forEach(bot => bot.quit());
  if (server.exitCode === null) {
    command('stop');
    await Promise.race([new Promise(resolve => server.once('exit', resolve)), sleep(30000)]);
    if (server.exitCode === null) server.kill();
  }
});
