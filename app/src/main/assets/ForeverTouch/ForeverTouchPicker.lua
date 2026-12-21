local _, addon = ...
local Actions = addon.actions
local PAGE_SIZE = 6

function addon.createSlotPicker(parent)
    local german = addon.german
    local picker = CreateFrame("Frame", nil, parent, "BackdropTemplate")
    picker:SetFrameStrata("DIALOG")
    picker:SetFrameLevel(parent:GetFrameLevel() + 12)
    picker:SetPoint("CENTER", UIParent, "CENTER", 0, 35)
    picker:SetSize(566, 392)
    picker:EnableMouse(true)
    picker:SetBackdrop({
        bgFile = "Interface\\Buttons\\WHITE8X8",
        edgeFile = "Interface\\Buttons\\WHITE8X8",
        edgeSize = 2,
    })
    picker:SetBackdropColor(.09, .075, .052, .98)
    picker:SetBackdropBorderColor(.61, .46, .26, .94)
    picker:Hide()

    local choices, page, onSelect = {}, 1, nil
    local currentKind = "spell"
    local assigned
    local rows = {}
    local function control(text, width, x, y, handler)
        local button = CreateFrame("Button", nil, picker, "UIPanelButtonTemplate")
        button:SetSize(width, 35)
        button:SetPoint("TOPLEFT", picker, "TOPLEFT", x, -y)
        button:SetText(text)
        button:SetScript("OnClick", handler)
        return button
    end

    local title = picker:CreateFontString(nil, "OVERLAY", "GameFontNormalLarge")
    title:SetPoint("TOPLEFT", picker, "TOPLEFT", 16, -14)
    title:SetText(german and "Slot belegen" or "Assign slot")
    control(CLOSE or (german and "Schließen" or "Close"), 106, 444, 8, function() picker:Hide() end)

    local empty = picker:CreateFontString(nil, "OVERLAY", "GameFontHighlight")
    empty:SetPoint("CENTER")
    local pages = picker:CreateFontString(nil, "OVERLAY", "GameFontHighlight")
    pages:SetPoint("BOTTOMRIGHT", picker, "BOTTOMRIGHT", -84, 19)

    local allRanks = false
    local ranks
    local categories = {
        { kind = "spell", label = german and "Zauberbuch" or "Spellbook",
            choices = function() return Actions.spellChoices(allRanks) end,
            empty = german and "Keine aktiven Zauber im Zauberbuch." or "No active spells in your spellbook." },
        { kind = "profession", label = german and "Berufe" or "Professions", choices = Actions.professionChoices,
            empty = german and "Keine aktiven Berufsaktionen gelernt." or "No learned profession actions." },
        { kind = "mount", label = german and "Reittiere" or "Mounts", choices = Actions.mountChoices,
            empty = german and "Noch keine Reittiere gesammelt." or "No collected mounts yet." },
        { kind = "item", label = german and "Taschen" or "Bags", choices = Actions.itemChoices,
            empty = german and "Keine benutzbaren Gegenstände in den Taschen." or "No usable items in your bags." },
        { kind = "macro", label = german and "Makros" or "Macros", choices = Actions.macroChoices,
            empty = german and "Noch keine Makros. Erstelle eins mit /macro." or "No macros yet. Create one with /macro." },
    }
    local previous, nextPage
    local function render()
        local total = math.max(1, math.ceil(#choices / PAGE_SIZE))
        page = math.min(page, total)
        for index, row in ipairs(rows) do
            local choice = choices[(page - 1) * PAGE_SIZE + index]
            row.binding = choice
            if choice then
                row.icon:SetTexture(choice.icon or Actions.texture(choice, {}))
                local isAssigned = Actions.sameBinding(assigned, choice)
                row.label:SetText(choice.name)
                row.background:SetColorTexture(isAssigned and .58 or .34, isAssigned and .44 or .27, .17, isAssigned and .85 or .38)
            end
            row:SetShown(choice ~= nil)
        end
        previous:SetEnabled(page > 1)
        nextPage:SetEnabled(page < total)
        for _, category in ipairs(categories) do
            local active = currentKind == category.kind
            category.button:SetEnabled(not active)
            if active then empty:SetText(category.empty) end
        end
        ranks:SetShown(currentKind == "spell")
        ranks:SetText(allRanks and (german and "Nur höchste Ränge" or "Highest ranks only")
            or (german and "Alle Ränge" or "All ranks"))
        pages:SetText(total > 1 and string.format("%d / %d", page, total) or "")
        empty:SetShown(#choices == 0)
    end

    local function showCategory(kind, locate, requireMatch)
        for _, category in ipairs(categories) do
            if kind == category.kind then
                local entries = category.choices()
                local target
                if locate and assigned then
                    for index, choice in ipairs(entries) do
                        if Actions.sameBinding(assigned, choice) then
                            target = math.ceil(index / PAGE_SIZE)
                            break
                        end
                    end
                end
                if requireMatch and not target then return false end
                currentKind, choices, page = kind, entries, target or 1
                render()
                return target ~= nil
            end
        end
    end

    for index, category in ipairs(categories) do
        category.button = control(category.label, 102, 16 + (index - 1) * 108, 51, function()
            showCategory(category.kind)
        end)
    end
    previous = control("‹", 54, 16, 345, function() page = page - 1; render() end)
    nextPage = control("›", 54, 496, 345, function() page = page + 1; render() end)

    ranks = control("", 168, 80, 345, function()
        allRanks = not allRanks
        showCategory("spell")
    end)

    for index = 1, PAGE_SIZE do
        local row = CreateFrame("Button", nil, picker)
        row:SetSize(532, 37)
        row:SetPoint("TOPLEFT", picker, "TOPLEFT", 17, -95 - (index - 1) * 40)
        row:RegisterForClicks("LeftButtonUp")
        local background = row:CreateTexture(nil, "BACKGROUND")
        background:SetAllPoints()
        row.background = background
        row.icon = row:CreateTexture(nil, "ARTWORK")
        row.icon:SetSize(31, 31)
        row.icon:SetPoint("LEFT", 4, 0)
        row.label = row:CreateFontString(nil, "OVERLAY", "GameFontHighlight")
        row.label:SetPoint("LEFT", row.icon, "RIGHT", 10, 0)
        row.label:SetPoint("RIGHT", row, "RIGHT", -6, 0)
        row.label:SetJustifyH("LEFT")
        row:SetScript("OnClick", function(self)
            if not self.binding or not onSelect then return end
            local callback = onSelect
            local binding = Actions.copyBinding(self.binding)
            picker:Hide()
            callback(binding)
        end)
        rows[index] = row
    end

    picker:SetScript("OnHide", function() onSelect, assigned = nil, nil end)
    function picker:Open(callback, initialKind, current)
        onSelect, assigned = callback, current
        self:SetScale(UIParent:GetHeight() / 720)
        local kind = initialKind or currentKind
        if assigned and assigned.keepRank then allRanks = true end
        local found = showCategory(kind, true)
        if assigned and assigned.kind == "spell" and kind == "spell" and not found then
            -- A spell that isn't in the spellbook can be a profession action or a mount.
            if not showCategory("profession", true, true) then showCategory("mount", true, true) end
        end
        self:Show()
    end

    return picker
end
