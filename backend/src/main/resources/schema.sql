-- SQLite，每次启动都跑，全部幂等

create table if not exists dc_menu (
  id integer primary key autoincrement,
  biz_day varchar(10) not null default '',   -- 哪一天的菜单
  type varchar(8) not null,
  name varchar(60) not null,
  sort_no int not null default 0
);
create unique index if not exists uk_dc_menu on dc_menu (biz_day, type, name);

create table if not exists dc_person (
  id varchar(40) primary key,
  biz_day varchar(10) not null default '',   -- 哪一天的人
  user_id varchar(40) not null default '',   -- 对应哪个登录账号
  name varchar(40) not null default '',
  sort_no int not null default 0
);

create table if not exists dc_order (
  biz_day varchar(10) not null,          -- yyyy-MM-dd
  person_id varchar(40) not null,
  content varchar(600) not null default '',
  confirmed integer not null default 0,  -- SQLite 没有 boolean，用 0/1
  price real not null default 0,         -- 这一单多少钱
  updated_at varchar(19) not null default (datetime('now','localtime')),
  primary key (biz_day, person_id)
);

create index if not exists idx_dc_order_day on dc_order (biz_day);

-- 初始菜单：整张表空的时候一次铺进去；你删掉的菜不会因为重启又长回来
insert into dc_menu (type, name, sort_no)
select t.type, t.name, t.sort_no from (
            select 'meat' as type, '红烧鲫鱼' as name, 1 as sort_no
  union all select 'meat', '红烧猪蹄', 2
  union all select 'meat', '油豆腐烧红烧肉', 3
  union all select 'meat', '鸡腿', 4
  union all select 'meat', '鱼香肉丝', 5
  union all select 'veg', '土豆丝', 1
  union all select 'veg', '西葫芦', 2
  union all select 'veg', '海带', 3
  union all select 'veg', '蘑菇片', 4
  union all select 'veg', '油炸豆腐', 5
  union all select 'veg', '绿豆芽', 6
) t
where not exists (select 1 from dc_menu);

-- 初始人员，同样只在空表时铺
insert into dc_person (id, name, sort_no)
select t.id, t.name, t.sort_no from (
            select 'p_xiao' as id, '肖' as name, 1 as sort_no
  union all select 'p_yu', '羽', 2
) t
where not exists (select 1 from dc_person);

-- ---------- 登录用户 ----------

create table if not exists dc_user (
  id varchar(40) primary key,
  username varchar(40) not null,
  password varchar(120) not null,          -- salt:sha256hex
  role varchar(10) not null default 'user', -- admin / user
  sort_no int not null default 0,
  created_at varchar(19) not null default (datetime('now','localtime'))
);
create unique index if not exists uk_dc_user on dc_user(username);

create table if not exists dc_token (
  token varchar(64) primary key,
  user_id varchar(40) not null,
  expires_at varchar(19) not null,
  created_at varchar(19) not null default (datetime('now','localtime'))
);
create index if not exists idx_dc_token_user on dc_token(user_id);

-- 每天点餐是否已截止
create table if not exists dc_day (
  biz_day varchar(10) primary key,
  closed int not null default 0,
  closed_at varchar(19) not null default '',
  closed_by varchar(40) not null default ''
);
