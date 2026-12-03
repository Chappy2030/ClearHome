' Two views, like Clear Home on Google TV: home (picture, clock, five channels) and the full
' grid (every channel over a dark shade). Down from home opens the grid; Up or Back closes it.

sub init()
    m.grid = m.top.FindNode("grid")
    m.clip = m.top.FindNode("clip")
    m.title = m.top.FindNode("title")
    m.clock = m.top.FindNode("clock")
    m.slide = m.top.FindNode("slide")
    m.items = []
    m.gridMode = false
    m.homeY = 765
    m.gridY = 130
    m.reg = CreateObject("roRegistrySection", "clearhome")
    if m.reg.Exists("title") then m.title.text = m.reg.Read("title")

    m.grid.ObserveField("itemSelected", "onSelected")
    m.grid.ObserveField("itemFocused", "onFocused")
    m.slide.ObserveField("state", "onSlideState")
    timer = m.top.FindNode("clockTimer")
    timer.ObserveField("fire", "updateClock")
    timer.control = "start"
    updateClock()
    setClip(false)
    m.grid.SetFocus(true)
end sub

sub updateClock()
    now = CreateObject("roDateTime")
    now.ToLocalTime()
    hour = now.GetHours() mod 12
    if hour = 0 then hour = 12
    minute = now.GetMinutes()
    mm = minute.ToStr()
    if minute < 10 then mm = "0" + mm
    m.clock.text = hour.ToStr() + ":" + mm
end sub

' Saved order first (or the usual favourites), then the other channels, then the inputs.
sub onApps()
    apps = m.top.apps
    byId = {}
    for each app in apps
        byId[app.id] = app
    end for
    first = loadOrder()
    sorted = []
    used = {}
    for each id in first
        if byId.DoesExist(id) and not used.DoesExist(id)
            sorted.Push(byId[id])
            used[id] = true
        end if
    end for
    for each kind in ["appl", "tvin"]
        for each app in apps
            if app.kind = kind and not used.DoesExist(app.id)
                sorted.Push(app)
                used[app.id] = true
            end if
        end for
    end for
    m.items = sorted
    showItems(0)
end sub

function loadOrder() as object
    if m.reg.Exists("order")
        saved = ParseJson(m.reg.Read("order"))
        if Type(saved) = "roArray" then return saved
    end if
    return ["12", "13", "291097", "31440", "837", "2285", "tvinput.dtv"]
end function

sub saveOrder()
    ids = []
    for each app in m.items
        ids.Push(app.id)
    end for
    m.reg.Write("order", FormatJson(ids))
    m.reg.Flush()
end sub

sub showItems(focus as integer)
    root = CreateObject("roSGNode", "ContentNode")
    for each app in m.items
        c = root.CreateChild("ContentNode")
        c.id = app.id
        c.title = app.name
        c.hdPosterUrl = "http://" + m.top.iconHost + ":8060/query/icon/" + app.id
    end for
    m.grid.content = root
    if m.items.Count() > 0 then m.grid.jumpToItem = focus
end sub

sub onSelected()
    index = m.grid.itemSelected
    if index >= 0 and index < m.items.Count() then m.top.launch = m.items[index].id
end sub

sub onFocused()
    if m.grid.itemFocused >= 5 and not m.gridMode then setMode(true)
end sub

sub setMode(grid as boolean)
    m.gridMode = grid
    m.slide.control = "stop"
    if grid then setClip(true)
    current = m.grid.translation
    if grid
        target = [130, m.gridY]
        shade = [0.0, 0.75]
        text = [1.0, 0.0]
        hint = [0.0, 1.0]
    else
        target = [130, m.homeY]
        shade = [0.75, 0.0]
        text = [0.0, 1.0]
        hint = [1.0, 0.0]
    end if
    m.top.FindNode("slideGrid").keyValue = [current, target]
    m.top.FindNode("slideShade").keyValue = shade
    m.top.FindNode("slideTitle").keyValue = text
    m.top.FindNode("slideClock").keyValue = text
    m.top.FindNode("slideHint").keyValue = hint
    m.slide.control = "start"
end sub

' At home only the first row shows; the rest of the grid is hidden below it.
sub setClip(grid as boolean)
    if grid
        m.clip.clippingRect = [0, 0, 1920, 1080]
    else
        m.clip.clippingRect = [0, 0, 1920, m.homeY + 225 + 40]
    end if
end sub

sub onSlideState()
    if m.slide.state = "stopped" and not m.gridMode then setClip(false)
end sub

' * (Options) moves the channel under the cursor to the very front.
sub moveToFront()
    index = m.grid.itemFocused
    if index <= 0 or index >= m.items.Count() then return
    app = m.items[index]
    m.items.Delete(index)
    m.items.Unshift(app)
    saveOrder()
    showItems(0)
end sub

function onKeyEvent(key as string, press as boolean) as boolean
    if not press then return false
    if key = "up" and m.gridMode
        setMode(false)
        return true
    else if key = "back" and m.gridMode
        m.grid.jumpToItem = m.grid.itemFocused mod 5
        setMode(false)
        return true
    else if key = "options"
        moveToFront()
        return true
    end if
    return false
end function
