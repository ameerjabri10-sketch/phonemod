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
  // Superflat slimes can otherwise kill the test players mid-run.
  'difficulty=peaceful',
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
  assert.match(log, /Enabling HungerGames v1\.15/);
  assert.match(log, /Enabling LibsDisguises/);
  const admin = await join('AdminTest');
  const player = await join('PlayerTest');
  const playerInfo = [];
  player._client.on('player_info', packet => playerInfo.push(packet));
  command('op AdminTest');
  await until('operator grant', () => log.includes('Made AdminTest a server operator'));
  await message(player, '/customweapon give PlayerTest', 'Unknown or incomplete command');
  await message(admin, '/customweapon give Nobody', 'not found');
  await message(admin, '/customweapon give PlayerTest not_real', 'Choose vampire');
  await message(admin, '/customweapon give PlayerTest thor', 'Gave 1 legendary');
  await until('Thor axe delivery', () => player.inventory.items().some(i => i.name === 'diamond_axe'));
  command('clear PlayerTest');
  await until('inventory cleared', () => !player.inventory.items().some(i => i.name === 'diamond_axe'));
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
  let nextWindow = new Promise(resolve => admin.once('windowOpen', resolve));
  await admin.clickWindow(20, 0, 0);
  window = await nextWindow;
  await admin.clickWindow(22, 0, 0);
  await until('settings saved', () =>
    fs.readFileSync(path.join(dir, 'plugins/HungerGames/config.yml'), 'utf8').includes('vote-seconds: 10'));
  await admin.clickWindow(22, 1, 0);
  nextWindow = new Promise(resolve => admin.once('windowOpen', resolve));
  await admin.clickWindow(49, 0, 0);
  window = await nextWindow;
  nextWindow = new Promise(resolve => admin.once('windowOpen', resolve));
  await admin.clickWindow(24, 0, 0);
  window = await nextWindow;
  await admin.clickWindow(19, 0, 0);
  await until('new twist enabled', () =>
    fs.readFileSync(path.join(dir, 'plugins/HungerGames/config.yml'), 'utf8').includes('regen: true'));
  await admin.clickWindow(19, 0, 0);
  await until('new twist disabled', () =>
    fs.readFileSync(path.join(dir, 'plugins/HungerGames/config.yml'), 'utf8').includes('regen: false'));
  const config = () => fs.readFileSync(path.join(dir, 'plugins/HungerGames/config.yml'), 'utf8');
  async function click(slot) {
    const next = new Promise(resolve => admin.once('windowOpen', resolve));
    await admin.clickWindow(slot, 0, 0);
    window = await next;
  }
  await click(49);
  await admin.clickWindow(39, 0, 0);
  await until('anonymous mode enabled', () => config().includes('anonymous-mode: true'));
  await admin.clickWindow(40, 0, 0);
  await until('legendaries off', () => config().includes('legendaries-enabled: false'));
  await message(admin, '/customweapon give PlayerTest thor', 'turned off');
  await admin.clickWindow(40, 0, 0);
  await until('legendaries on', () => config().includes('legendaries-enabled: true'));
  await click(31);
  for (const slot of [10, 11, 12, 13, 14, 15, 16, 19, 20, 21]) await admin.clickWindow(slot, 0, 0);
  await until('all extras enabled', () => ((config().split('extras:')[1] || '').match(/: true/g) || []).length >= 10);
  admin.closeWindow(window);
  await message(admin, '/hg build 4', 'Arena center saved');
  await message(admin, '/leaderboard', 'Leaderboard placed');
  command('tag @e[type=minecraft:text_display] add winsboard');
  await until('wins board tagged', () => log.includes('Added tag'));
  await message(admin, '/leaderboard kills', 'Leaderboard placed');
  const votes = [admin, player].map(bot => new Promise(resolve => bot.once('windowOpen', resolve)));
  admin.chat('/br start');
  const ballots = await Promise.all(votes);
  assert.equal(ballots[0].inventoryStart, 45);
  await admin.clickWindow(33, 0, 0);
  await player.clickWindow(33, 0, 0);
  await admin.clickWindow(38, 0, 0);
  await player.clickWindow(38, 0, 0);
  await until('gear and length vote result', () => /Vote result: arena 4.*OP gear, Short game/.test(log), 30000);
  await sleep(8000);
  command('tp PlayerTest AdminTest');
  await until('anonymous opponent appears', () => playerInfo.some(packet => JSON.stringify(packet).includes('Player1')
    || JSON.stringify(packet).includes('Player2')));
  command('execute at AdminTest run tp PlayerTest ~10 ~ ~');
  await sleep(500);
  await until('starter kit', () => admin.inventory.items().some(i => i.name === 'bread'));
  await until('double hearts', () => admin.health === 40);
  const ground = admin.entity.position.floored().offset(1, -1, 0);
  const water = ground.offset(0, 1, 0);
  const web = water.offset(1, 0, 0);
  command(`setblock ${ground.x} ${ground.y} ${ground.z} minecraft:stone`);
  command(`setblock ${water.x} ${water.y} ${water.z} minecraft:air`);
  command(`setblock ${web.x} ${web.y} ${web.z} minecraft:cobweb`);
  command('give AdminTest water_bucket');
  await until('bucket and web ready', () => admin.inventory.items().some(i => i.name === 'water_bucket')
    && admin.blockAt(web)?.name === 'cobweb' && admin.blockAt(ground)?.name === 'stone');
  await admin.equip(admin.inventory.items().find(i => i.name === 'water_bucket'), 'hand');
  await admin.lookAt(ground.offset(0.5, 1, 0.5));
  admin.activateItem();
  await until('water clears protected web', () => admin.blockAt(web)?.name !== 'cobweb');
  command('clear AdminTest');
  command('give AdminTest diamond 6');
  command('give AdminTest iron_block 2');
  command('give AdminTest stick 4');
  await until('crafting ingredients', () => {
    const items = admin.inventory.items();
    return ['diamond', 'iron_block', 'stick'].every(name => items.some(i => i.name === name));
  });
  const pos = admin.entity.position.floored().offset(1, 0, 0);
  command(`setblock ${pos.x} ${pos.y} ${pos.z} minecraft:crafting_table`);
  await until('crafting table', () => admin.blockAt(pos)?.name === 'crafting_table');
  window = await admin.openBlock(admin.blockAt(pos));
  async function fillThor() {
    for (const [name, slots] of [['diamond', [1, 3, 4]], ['iron_block', [2]], ['stick', [5, 8]]]) {
      const source = window.slots.findIndex((item, index) => index >= window.inventoryStart && item?.name === name);
      assert(source >= 0, `Missing ${name} in crafting inventory`);
      await admin.clickWindow(source, 0, 0);
      for (const slot of slots) await admin.clickWindow(slot, 1, 0);
      if (admin.currentWindow.selectedItem) await admin.clickWindow(source, 0, 0);
    }
    await sleep(500);
  }
  await fillThor();
  assert.equal(window.slots[0]?.name, 'diamond_axe', 'Thor recipe should appear');
  await admin.clickWindow(0, 0, 1);
  await until('shift-click denied', () => admin.messages.some(s => s.includes('empty cursor')));
  assert.equal(window.slots[0]?.name, 'diamond_axe', 'shift-click should not consume the recipe');
  const before = player.messages.length;
  await admin.clickWindow(0, 0, 0);
  await until('legendary announcement', () =>
    player.messages.slice(before).some(s => s.includes('crafted') && s.includes('cannot be crafted again')));
  await admin.clickWindow(window.inventoryStart, 0, 0);
  await fillThor();
  assert.equal(window.slots[0], null, 'Thor should not be craftable twice in the round');
  admin.closeWindow(window);
  command('damage PlayerTest 1000 minecraft:player_attack by AdminTest');
  await until('winner announced', () => /Player\d+ has fallen/.test(log));
  await sleep(12000); // winner fireworks, then the arena resets
  await until('double hearts removed', () => admin.health === 20);
  command(`execute if block ${web.x} ${web.y} ${web.z} minecraft:cobweb run say Arena web restored`);
  await until('arena web restored', () => log.includes('Arena web restored'));
  await message(player, '/leaderboard', 'AdminTest: 1 win');
  await message(player, '/leaderboard kills', 'AdminTest: 1 kill');
  command('data get entity @e[type=minecraft:text_display,tag=winsboard,limit=1] text');
  await until('floating board updated', () => /has the following entity data:.*AdminTest/.test(log));
  command('data get entity @e[type=minecraft:text_display,tag=!winsboard,limit=1] text');
  await until('kill board updated', () => /entity data:.*TOP KILLS.*AdminTest.*1 kill/.test(log));
  const third = await join('ThirdTest');
  const fourth = await join('FourthTest');
  const teamBots = [admin, player, third, fourth];
  const teamVotes = teamBots.map(bot => new Promise(resolve => bot.once('windowOpen', resolve)));
  admin.chat('/br start');
  await Promise.all(teamVotes);
  for (const bot of teamBots) await bot.clickWindow(13, 0, 0);
  const beforeTeamVote = log.length;
  await until('duos vote result', () => /Vote result: arena 4, Duos/.test(log.slice(beforeTeamVote)), 30000);
  command('hgdisguisetest');
  await until('per-viewer disguise checks', () => log.includes('HG disguise visibility checks passed'));
  const mateName = log.match(/HG admin teammate (\w+)/)?.[1];
  const mate = teamBots.find(bot => bot.username === mateName);
  const enemy = teamBots.find(bot => bot !== admin && bot !== mate);
  assert(mate && enemy, 'team check should identify a teammate and opponent');
  let mateChat, enemyChat;
  mate._client.on('player_chat', packet => { if (packet.plainMessage === 'anonymous check') mateChat = packet; });
  enemy._client.on('player_chat', packet => { if (packet.plainMessage === 'anonymous check') enemyChat = packet; });
  admin.chat('anonymous check');
  await until('teammate chat name', () => (JSON.stringify(mateChat?.unsignedChatContent) || '').includes('<AdminTest>'));
  await until('opponent chat name', () => /<Player\d+>/.test(JSON.stringify(enemyChat?.unsignedChatContent) || ''));
  await message(admin, '/br stop', 'The game was stopped');
  command('hgdisguisetest cleared');
  await until('disguises removed', () => log.includes('HG disguises cleared'));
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
