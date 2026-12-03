sub init()
    m.body = m.top.FindNode("body")
    m.ring = m.top.FindNode("ring")
    m.icon = m.top.FindNode("icon")
    m.name = m.top.FindNode("name")
    m.icon.ObserveField("loadStatus", "onLoad")
end sub

sub onContent()
    item = m.top.itemContent
    if item = invalid then return
    m.name.text = item.title
    m.name.visible = true
    m.icon.uri = item.hdPosterUrl
end sub

' Show the channel's name only when it has no artwork.
sub onLoad()
    m.name.visible = (m.icon.loadStatus <> "ready")
end sub

sub onFocus()
    p = m.top.focusPercent
    s = 1.0 + 0.08 * p
    m.body.scale = [s, s]
    m.ring.opacity = p
end sub
