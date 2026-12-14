/** teams.html: create and list teams and players. */
import { apiGet, apiPost, setBusy, showError, showSuccess } from './api.js';

const POSITION_LABELS = {
  SETTER: 'Разпределител',
  OUTSIDE_HITTER: 'Посрещач',
  OPPOSITE: 'Диагонал',
  MIDDLE_BLOCKER: 'Централен блокировач',
  LIBERO: 'Либеро',
};

const message = document.querySelector('#message');
const teamForm = document.querySelector('#team-form');
const teamName = document.querySelector('#team-name');
const teamList = document.querySelector('#teams');
const teamsEmpty = document.querySelector('#teams-empty');
const playerForm = document.querySelector('#player-form');
const playerName = document.querySelector('#player-name');
const playerTeam = document.querySelector('#player-team');
const playerPosition = document.querySelector('#player-position');
const playerFilter = document.querySelector('#player-filter');
const playerRows = document.querySelector('#players');
const playersEmpty = document.querySelector('#players-empty');

playerPosition.replaceChildren(new Option('Без позиция', ''),
  ...Object.entries(POSITION_LABELS).map(([value, label]) => new Option(label, value)));

teamForm.addEventListener('submit', createTeam);
playerForm.addEventListener('submit', createPlayer);
playerFilter.addEventListener('change', loadPlayers);

await loadTeams();
await loadPlayers();

async function loadTeams() {
  try {
    renderTeams(await apiGet('/api/teams'));
  } catch (error) {
    showError(message, error);
  }
}

function renderTeams(teams) {
  teamList.replaceChildren(...teams.map((team) => {
    const item = document.createElement('li');
    item.textContent = team.name;
    return item;
  }));
  teamsEmpty.hidden = teams.length > 0;
  fillTeamOptions(playerTeam, teams, 'Избери отбор');
  fillTeamOptions(playerFilter, teams, 'Всички отбори');
}

/** Rebuilds the options of a team select and keeps the selected team if it is still there. */
function fillTeamOptions(select, teams, emptyLabel) {
  const selected = select.value;
  select.replaceChildren(new Option(emptyLabel, ''), ...teams.map((team) => new Option(team.name, team.id)));
  select.value = teams.some((team) => String(team.id) === selected) ? selected : '';
}

async function loadPlayers() {
  const teamId = playerFilter.value;
  const path = teamId ? `/api/players?teamId=${encodeURIComponent(teamId)}` : '/api/players';
  try {
    renderPlayers(await apiGet(path));
  } catch (error) {
    showError(message, error);
  }
}

function renderPlayers(players) {
  playerRows.replaceChildren(...players.map((player) => {
    const row = document.createElement('tr');
    row.append(
      cell(player.name),
      cell(POSITION_LABELS[player.position] ?? '—'),
      cell(player.teamName),
    );
    return row;
  }));
  playersEmpty.hidden = players.length > 0;
}

function cell(text) {
  const td = document.createElement('td');
  td.textContent = text;
  return td;
}

async function createTeam(event) {
  event.preventDefault();
  setBusy(teamForm, true);
  try {
    const team = await apiPost('/api/teams', { name: teamName.value });
    teamName.value = '';
    showSuccess(message, `Отборът „${team.name}“ е добавен.`);
    await loadTeams();
  } catch (error) {
    // The typed name stays in the field, so it can be corrected.
    showError(message, error);
  } finally {
    setBusy(teamForm, false);
    teamName.focus();
  }
}

async function createPlayer(event) {
  event.preventDefault();
  setBusy(playerForm, true);
  try {
    const player = await apiPost('/api/players', {
      name: playerName.value,
      teamId: playerTeam.value ? Number(playerTeam.value) : null,
      position: playerPosition.value || null,
    });
    // Team and position stay selected, so the next player of the same team is quick to add.
    playerName.value = '';
    showSuccess(message, `Играчът „${player.name}“ е добавен в ${player.teamName}.`);
    await loadPlayers();
  } catch (error) {
    showError(message, error);
  } finally {
    setBusy(playerForm, false);
    playerName.focus();
  }
}
