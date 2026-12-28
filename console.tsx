import {
	isLoopback,
	PI_WORKSPACE,
	PublicBase,
	RolePlaces,
	type SessionId,
	type SignInId,
	type WorkspaceId,
} from "@earendil-works/pi-roam/v1";
import { CodingApp } from "@earendil-works/pi-roam/v1/coding";
import { SessionWorkspace } from "@earendil-works/pi-roam/v1/sessions";
import { MySignIns } from "@earendil-works/pi-roam/v1/sign-in";
import {
	ErrorLine,
	homePath,
	navigate,
	useAction,
	useHeld,
	useMe,
	useSelection,
	useWorkspace,
} from "@earendil-works/pi-roam/v1/web";
import { pageSignIn, SignInAnotherDevice } from "@earendil-works/pi-roam/v1/web/sign-in";

import { useState } from "react";
import { Connections, feeds } from "./contract.ts";
import { QuickConnection, RegularConnection } from "./pairing.tsx";
import s from "./screen.module.css";
import { Collaborate } from "./sharing.tsx";

const scopes = { my: "手机与平板", session: "共享单个会话", pi: "共享整台 Pi" };
const filters = { recent: "最近", working: "运行中", waiting: "等我回复", failed: "失败" };
function go(id: WorkspaceId) {
	navigate(`/at/w/${encodeURIComponent(id)}?app=${CodingApp}`);
}

function PairPhone() {
	const [quick, selectQuick] = useState(false);
	const me = useMe();
	const address = useHeld(PublicBase, {}, ["host"]);
	const direct =
		address.kind === "ready" &&
		address.held.data.host !== null &&
		(location.protocol === "https:" || isLoopback(new URL(location.href)));
	return (
		<section className={s.panel} data-phone="">
			<h2 className={s.title}>添加设备</h2>
			{me?.kind === "person" && me.owner ? (
				<>
					<fieldset className={s.filters} aria-label="连接方式">
						<button type="button" data-regular-mode="" aria-pressed={!quick} onClick={() => selectQuick(false)}>
							常用设备
						</button>
						<button type="button" data-quick-mode="" aria-pressed={quick} onClick={() => selectQuick(true)}>
							临时连接
						</button>
					</fieldset>
					<p className={s.note}>请保持 Mac 联网，确认 Global → Radius 中的远程访问为 Online。</p>
					{quick ? <QuickConnection /> : <RegularConnection />}
				</>
			) : (
				<p>请使用自己的账号登录，或请主机所有者发送协作邀请。</p>
			)}
			{direct && (
				<details>
					<summary>通过 HTTPS 登录另一台设备</summary>
					<SignInAnotherDevice start="hint" />
				</details>
			)}
		</section>
	);
}
function LiveSession({ session }: { session: SessionId }) {
	const hold = useWorkspace(session, ["info"]);
	if (hold.kind !== "ready") return null;
	return (
		<button type="button" className={s.sessionRow} data-resume="" onClick={() => go(session)}>
			继续 · {hold.held.data.info.name || "未命名会话"} ↗
		</button>
	);
}
function Devices({ label, rename }: { label: string; rename: (text: string) => void }) {
	const live = useHeld(Connections, {}, ["online"]);
	const logins = useHeld(MySignIns, {}, ["list"]);
	const current = pageSignIn();
	const [target, setTarget] = useState<SignInId>();
	const [editing, setEditing] = useState(false);
	const action = useAction();
	const clients = live.kind === "ready" ? live.held.data.online : [];
	const list = logins.kind === "ready" ? logins.held.data.list : undefined;
	return (
		<section className={s.panel} data-devices="">
			<div className={s.line}>
				<h2 className={s.title}>我的设备</h2>
				<button className={s.button} type="button" onClick={() => setEditing(!editing)}>
					本机改名
				</button>
			</div>
			{editing ? (
				<form
					className={s.line}
					onSubmit={(event) => {
						event.preventDefault();
						rename(String(new FormData(event.currentTarget).get("name") ?? "").trim());
						setEditing(false);
					}}
				>
					<input className={s.input} name="name" aria-label="本机名称" maxLength={48} defaultValue={label} />
					<button type="submit" className={s.primary}>
						保存
					</button>
				</form>
			) : (
				<p className={s.note}>
					当前 · {label || list?.rows.find((x) => x.signIn === current)?.label || "此浏览器"}
				</p>
			)}
			{clients
				.filter((x) => x.id !== current)
				.map((client) => (
					<div key={client.id} data-peer="" className={s.guide}>
						<strong>
							{client.label || list?.rows.find((x) => x.signIn === client.id)?.label || "另一台设备"}
						</strong>{" "}
						· 在线
						{client.open.map((session) => (
							<LiveSession key={session} session={session} />
						))}
					</div>
				))}
			<details>
				<summary>管理登录与撤销授权</summary>
				{logins.kind === "ready" &&
					list?.rows.map((row) => (
						<div className={s.line} key={row.signIn}>
							<span className={s.grow}>
								{row.label || "浏览器"}
								<br />
								<small>{new Date(row.lastUsedAt).toLocaleString()}</small>
							</span>
							{row.signIn === current
								? "本机"
								: current &&
									(target === row.signIn ? (
										<>
											<button className={s.button} type="button" onClick={() => setTarget(undefined)}>
												取消
											</button>
											<button
												className={s.button}
												type="button"
												disabled={action.pending}
												onClick={() =>
													action.run(async (ctx) => {
														await logins.held.plain.revoke({ signIn: row.signIn }, ctx);
														setTarget(undefined);
													})
												}
											>
												确认撤销
											</button>
										</>
									) : (
										<button className={s.button} type="button" onClick={() => setTarget(row.signIn)}>
											撤销登录
										</button>
									))}
						</div>
					))}
				{logins.kind === "ready" && list?.moreAfter && (
					<button
						type="button"
						className={s.button}
						onClick={() => action.run((ctx) => logins.held.plain.more(ctx))}
					>
						更多登录
					</button>
				)}
				<ErrorLine text={action.error} />
			</details>
		</section>
	);
}
function SessionButton({ id, name }: { id: WorkspaceId; name: string }) {
	return (
		<button type="button" className={s.sessionRow} data-session={id} onClick={() => go(id)}>
			<span className={s.grow}>{name || "未命名会话"}</span>
			<span className={s.jump}>↗</span>
		</button>
	);
}
function Sessions() {
	const [filter, select] = useState<keyof typeof filters>("recent");
	const result = useSelection(feeds[filter], { workspace: PI_WORKSPACE });
	const action = useAction();
	const direct = useHeld(
		RolePlaces,
		result.kind === "unavailable"
			? { under: PI_WORKSPACE, kind: SessionWorkspace.name, containers: false, makes: "", activity: true }
			: undefined,
		["list"],
	);
	const rows =
		result.kind === "ready"
			? result.rows.map((x) => ({ id: x.row, name: x.name }))
			: direct.kind === "ready"
				? direct.held.data.list.rows
						.filter(
							(x) =>
								filter === "recent" || x.activity?.attention === (filter === "waiting" ? "needs-you" : filter),
						)
						.map((x) => ({ id: x.workspace, name: x.name }))
				: [];
	return (
		<section className={s.panel}>
			<div className={s.line}>
				<h2 className={s.title}>会话</h2>
				<button className={s.button} type="button" onClick={() => navigate(homePath(["~inbox"], CodingApp))}>
					收件箱 ↗
				</button>
			</div>
			<div className={s.filters}>
				{(Object.keys(filters) as (keyof typeof filters)[]).map((key) => (
					<button type="button" key={key} aria-pressed={key === filter} onClick={() => select(key)}>
						{filters[key]}
					</button>
				))}
			</div>
			{result.kind === "failed" ? (
				<ErrorLine text={result.error} />
			) : rows.length === 0 ? (
				<p className={s.note}>{result.kind === "loading" ? "读取中…" : "没有可显示的会话"}</p>
			) : (
				rows.map((x) => <SessionButton key={x.id} {...x} />)
			)}
			{result.kind === "ready" && result.moreAfter && (
				<button
					type="button"
					className={s.button}
					disabled={action.pending}
					onClick={() => action.run((ctx) => result.more(ctx))}
				>
					加载更多
				</button>
			)}
			<ErrorLine text={action.error} />
		</section>
	);
}
export function Console(props: { label: string; rename: (text: string) => void }) {
	const [scope, setScope] = useState<keyof typeof scopes>("my");
	return (
		<main className={s.screen} data-remote-console="">
			<div className={s.body}>
				<header className={s.line}>
					<h1>Pi Remote</h1>
					<button type="button" className={s.button} onClick={() => navigate(homePath([], CodingApp))}>
						打开工作区 ↗
					</button>
				</header>
				<div className={s.columns}>
					<div>
						<div className={s.filters}>
							{(Object.keys(scopes) as (keyof typeof scopes)[]).map((key) => (
								<button
									type="button"
									data-scope={key}
									key={key}
									aria-pressed={key === scope}
									onClick={() => setScope(key)}
								>
									{scopes[key]}
								</button>
							))}
						</div>
						{scope === "my" ? <PairPhone /> : <Collaborate key={scope} mode={scope} />}
					</div>
					<div>
						<Sessions />
						<Devices {...props} />
					</div>
				</div>
			</div>
		</main>
	);
}
