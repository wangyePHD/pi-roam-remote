import { type InviteId, isLoopback, PI_WORKSPACE, PublicBase, type WorkspaceId } from "@earendil-works/pi-roam/v1";
import {
	ErrorLine,
	ManageDialog,
	useAction,
	useHeld,
	useSelection,
	useWorkspace,
} from "@earendil-works/pi-roam/v1/web";
import { PublicAddressPartsAt, QrCode } from "@earendil-works/pi-roam/v1/web/things";
import { useState } from "react";
import { feeds } from "./contract.ts";
import s from "./screen.module.css";

export function Collaborate({ mode }: { mode: "session" | "pi" }) {
	return (
		<section className={s.panel} data-collaborate={mode}>
			<h2 className={s.title}>{mode === "session" ? "邀请对方共同操作一个会话" : "邀请对方共同使用这台 Pi"}</h2>
			{mode === "session" ? <PickSession /> : <Invitation workspace={PI_WORKSPACE} />}
		</section>
	);
}

function PickSession() {
	const sessions = useSelection(feeds.recent, { workspace: PI_WORKSPACE });
	const action = useAction();
	const [selected, setSelected] = useState<WorkspaceId>();
	if (sessions.kind === "failed") return <ErrorLine text={sessions.error} />;
	if (sessions.kind === "unavailable") return <p className={s.note}>请让主机所有者或会话管理员生成邀请。</p>;
	if (sessions.kind !== "ready") return <p className={s.note}>正在读取会话…</p>;
	if (selected !== undefined)
		return (
			<>
				<button type="button" className={s.button} onClick={() => setSelected(undefined)}>
					← 重选会话
				</button>
				<Invitation key={selected} workspace={selected} />
			</>
		);
	return (
		<>
			<p className={s.note}>选择要共享的会话。对方可以查看历史、发送和停止任务；不会因此获得其他会话的权限。</p>
			<div className={s.picker}>
				{sessions.rows.length === 0 && <p className={s.note}>还没有会话。请先在工作区新建一个会话。</p>}
				{sessions.rows.map((row) => (
					<button
						key={row.row}
						type="button"
						data-pick-session={row.row}
						className={s.sessionRow}
						onClick={() => setSelected(row.row)}
					>
						<span className={s.grow}>{row.name || "未命名会话"}</span>
						<span className={s.jump}>选择 →</span>
					</button>
				))}
				{sessions.moreAfter && (
					<button
						type="button"
						className={s.button}
						disabled={action.pending}
						onClick={() => action.run((ctx) => sessions.more(ctx))}
					>
						更多会话
					</button>
				)}
			</div>
			<ErrorLine text={action.error} />
		</>
	);
}

function Invitation({ workspace }: { workspace: WorkspaceId }) {
	const whole = workspace === PI_WORKSPACE;
	const hold = useWorkspace(workspace, ["info"]);
	const base = useHeld(PublicBase, {}, ["base"]);
	const share = hold.kind === "ready" ? hold.held.can.share : undefined;
	const action = useAction(share);
	const [made, setMade] = useState<{ url: string; invite: InviteId }>();
	const [manage, setManage] = useState(false);
	const [copied, setCopied] = useState(false);
	const [editor, setEditor] = useState(false);
	const [showEntry, setShowEntry] = useState(false);
	if (hold.kind === "loading" || base.kind === "loading") return <p className={s.note}>正在检查共享权限…</p>;
	if (!share || hold.kind !== "ready") return <p className={s.note}>你没有这里的共享权限，请让管理员发出邀请。</p>;
	const route = base.kind === "ready" && new URL(base.held.data.base ?? location.origin, location.origin);
	const reachable = route && route.protocol === "https:" && !isLoopback(route);
	const { info } = hold.held.data;
	const scope = whole ? "整台 Pi" : info.name || "未命名会话";
	return (
		<>
			<div className={s.guide}>
				<strong data-invite-scope="">
					{scope} · {editor ? "编辑者" : "参与者"}
				</strong>
				<p>
					{whole
						? "对方可操作所有继承全局权限的项目和会话，包括以后新增的会话。不包含私有项目或私有会话。"
						: "只授予这个会话的参与权限。对方已有的其他权限保持不变。"}
				</p>
				{whole && (
					<label className={s.editor}>
						<input
							type="checkbox"
							checked={editor}
							disabled={!!made || action.pending}
							onChange={(e) => setEditor(e.target.checked)}
						/>
						允许新建会话并编辑全局配置（Editor）
					</label>
				)}
				{editor && <p>仅限可信合作者：编辑者也可修改共享项目、模型和工具配置。只需共同对话时请取消勾选。</p>}
				<p className={s.note}>
					对方使用自己的身份加入，可查看历史并指挥 Agent 使用会话已有的工具。邀请限用一次，10
					分钟内领取。加入后权限持续有效，需在「管理共享」中移除。
				</p>
			</div>
			{!reachable && !made ? (
				<div data-invite-offline="">
					<p>请先开启 Radius 远程访问，或配置手机可访问的 HTTPS 地址。</p>
					<PublicAddressPartsAt slot="invite" />
				</div>
			) : !made ? (
				<button
					type="button"
					className={s.primary}
					data-invite-make=""
					disabled={action.pending}
					onClick={() =>
						action.run(async (ctx) => {
							const link = await share.invite(
								{
									role: editor ? "editor" : "participant",
									uses: 1,
									expires: 600000,
								},
								ctx,
							);
							setCopied(false);
							setShowEntry(false);
							const url = new URL(link.url, location.origin);
							// The Radius invite path is opaque. Pass the public shell path to the app separately.
							if (
								route &&
								route.origin === "https://radius.earendil.com" &&
								url.origin === route.origin &&
								!url.hash &&
								/^\/pi\/[^/]+\/[^/]+$/.test(route.pathname)
							) {
								url.hash = `roam-entry=${route.pathname}`;
							}
							setMade({ ...link, url: url.href });
						})
					}
				>
					生成一次性邀请二维码
				</button>
			) : (
				<div data-invite-made="">
					{reachable &&
						route.pathname.startsWith("/pi/") &&
						!new URL(made.url).hash.startsWith("#roam-entry=") && (
							<fieldset className={s.filters} aria-label="二维码用途">
								<button type="button" aria-pressed={!showEntry} onClick={() => setShowEntry(false)}>
									一次性邀请
								</button>
								<button type="button" aria-pressed={showEntry} onClick={() => setShowEntry(true)}>
									已加入，保存常用入口
								</button>
							</fieldset>
						)}
					{showEntry && reachable && route.pathname.startsWith("/pi/") ? (
						<>
							<div className={s.code}>
								<QrCode label="Radius 常用入口" text={route.href} />
							</div>
							<p className={s.note}>加入成功后，再扫此码保存主机入口。入口本身不授予任何权限。</p>
						</>
					) : new URL(made.url).protocol === "https:" && !isLoopback(new URL(made.url)) ? (
						<>
							<div className={s.code}>
								<QrCode label="协作邀请二维码" text={made.url} />
							</div>
							<p className={s.note}>让对方用 Pi remote 扫码，或复制链接给对方。收起面板不会撤销邀请码。</p>
							<div className={s.line}>
								<input
									className={s.input}
									data-invite-url=""
									aria-label="邀请链接"
									readOnly
									value={made.url}
									onFocus={(event) => event.currentTarget.select()}
								/>
								<button
									className={s.button}
									type="button"
									onClick={() =>
										action.run(async () => {
											await navigator.clipboard.writeText(made.url);
											setCopied(true);
										})
									}
								>
									{copied ? "已复制" : "复制邀请链接"}
								</button>
							</div>
						</>
					) : (
						<p>当前链接仅主机可用，请作废并检查远程地址。</p>
					)}
					<button
						type="button"
						className={s.button}
						disabled={action.pending}
						data-invite-cancel=""
						onClick={() =>
							action.run(async (ctx) => {
								await share.revokeInvite({ invite: made.invite, removePeople: false }, ctx);
								setMade(undefined);
							})
						}
					>
						作废邀请码
					</button>
				</div>
			)}
			<button type="button" className={s.button} data-invite-manage="" onClick={() => setManage(true)}>
				管理共享
			</button>
			{manage && <ManageDialog workspace={workspace} onClose={() => setManage(false)} />}
			<ErrorLine text={action.error} />
		</>
	);
}
