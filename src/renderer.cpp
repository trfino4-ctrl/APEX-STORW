#include "renderer.hpp"
#include <cstdint>
namespace apex {
namespace {
constexpr SDL_Color BG{10,13,22,255}, PANEL{20,26,40,255}, PANEL2{28,37,55,255};
constexpr SDL_Color WHITE{240,244,250,255}, MUTED{133,148,169,255};
constexpr SDL_Color ACCENT{0,210,190,255}, ORANGE{255,166,76,255};
const uint8_t* glyph(char c) {
    static const uint8_t blank[7] = {};
    static const uint8_t font[36][7] = {
        {14,17,17,31,17,17,17},{30,17,17,30,17,17,30},{14,17,16,16,16,17,14},
        {30,17,17,17,17,17,30},{31,16,16,30,16,16,31},{31,16,16,30,16,16,16},
        {14,17,16,23,17,17,15},{17,17,17,31,17,17,17},{14,4,4,4,4,4,14},
        {7,2,2,2,18,18,12},{17,18,20,24,20,18,17},{16,16,16,16,16,16,31},
        {17,27,21,21,17,17,17},{17,25,21,19,17,17,17},{14,17,17,17,17,17,14},
        {30,17,17,30,16,16,16},{14,17,17,17,21,18,13},{30,17,17,30,20,18,17},
        {15,16,16,14,1,1,30},{31,4,4,4,4,4,4},{17,17,17,17,17,17,14},
        {17,17,17,17,17,10,4},{17,17,17,21,21,21,10},{17,17,10,4,10,17,17},
        {17,17,10,4,4,4,4},{31,1,2,4,8,16,31},
        {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{14,17,1,2,4,8,31},
        {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
        {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
        {14,17,17,15,1,1,14}
    };
    if (c >= 'a' && c <= 'z') c = char(c - 'a' + 'A');
    if (c >= 'A' && c <= 'Z') return font[c-'A'];
    if (c >= '0' && c <= '9') return font[26+c-'0'];
    return blank;
}
}
bool Renderer::initialize() {
    window_ = SDL_CreateWindow("APEX STORE", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED, 1280, 720, SDL_WINDOW_FULLSCREEN);
    if (!window_) return false;
    renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_ACCELERATED | SDL_RENDERER_PRESENTVSYNC);
    if (!renderer_) renderer_ = SDL_CreateRenderer(window_, -1, SDL_RENDERER_SOFTWARE);
    return renderer_ != nullptr;
}
void Renderer::fill(int x,int y,int w,int h,SDL_Color color) {
    SDL_SetRenderDrawColor(renderer_,color.r,color.g,color.b,color.a);
    SDL_Rect rect{x,y,w,h}; SDL_RenderFillRect(renderer_,&rect);
}
void Renderer::drawText(const std::string& value,int x,int y,int scale,SDL_Color color) {
    SDL_SetRenderDrawColor(renderer_,color.r,color.g,color.b,color.a);
    int cursor=x;
    for(char c:value) {
        if(c==' ') { cursor+=6*scale; continue; }
        const uint8_t* rows=glyph(c);
        for(int row=0;row<7;++row) for(int col=0;col<5;++col)
            if(rows[row] & (1u << (4-col))) {
                SDL_Rect p{cursor+col*scale,y+row*scale,scale,scale}; SDL_RenderFillRect(renderer_,&p);
            }
        cursor+=6*scale;
    }
}
void Renderer::showHome(const Store& store) { (void)store; }
bool Renderer::handle(InputAction action,Store& store) {
    const int count=static_cast<int>(store.games().size());
    switch(action) {
        case InputAction::Exit: return false;
        case InputAction::Left: selectedNav_=(selectedNav_+3)%4; break;
        case InputAction::Right: selectedNav_=(selectedNav_+1)%4; break;
        case InputAction::Up: if(count) selectedGame_=(selectedGame_+count-1)%count; break;
        case InputAction::Down: if(count) selectedGame_=(selectedGame_+1)%count; break;
        case InputAction::Confirm:
            message_=selectedNav_==0?"GAME SELECTED":selectedNav_==1?"APPLICATIONS COMING SOON":selectedNav_==2?"YOUR LIBRARY":"SETTINGS"; break;
        case InputAction::Back: message_="APEX STORE"; break;
        case InputAction::Options: message_="OPTIONS"; break;
        default: break;
    }
    return true;
}
void Renderer::present() {
    if(!renderer_) return;
    SDL_SetRenderDrawColor(renderer_,BG.r,BG.g,BG.b,BG.a); SDL_RenderClear(renderer_);
    fill(0,0,1280,82,PANEL); drawText("APEX STORE",54,25,4,WHITE);
    drawText("HOME",630,32,2,selectedNav_==0?ACCENT:MUTED);
    drawText("APPS",755,32,2,selectedNav_==1?ACCENT:MUTED);
    drawText("LIBRARY",860,32,2,selectedNav_==2?ACCENT:MUTED);
    drawText("SETTINGS",1030,32,2,selectedNav_==3?ACCENT:MUTED);
    fill(48,105,1184,190,PANEL2); drawText("WELCOME TO APEX",82,137,4,WHITE);
    drawText("YOUR PS4 HOME FOR GAMES AND APPS",84,193,2,MUTED);
    fill(84,236,186,4,ACCENT); fill(1000,138,180,112,PANEL);
    drawText("STORE",1042,170,3,ACCENT); drawText("9.00",1060,215,2,WHITE);
    drawText("FEATURED GAMES",54,330,3,WHITE);
    const int cardX[4]={54,352,650,948};
    const char* names[4]={"GTA V","RDR 2","MINECRAFT","ASTRO"};
    const char* tags[4]={"ACTION","ADVENTURE","SANDBOX","PLATFORM"};
    for(int i=0;i<4;++i) {
        const bool active=i==selectedGame_;
        fill(cardX[i],378,276,210,active?PANEL2:PANEL); fill(cardX[i],378,276,8,active?ACCENT:ORANGE);
        fill(cardX[i]+18,406,240,104,PANEL2);
        drawText(names[i],cardX[i]+32,440,3,active?ACCENT:WHITE);
        drawText(tags[i],cardX[i]+20,530,1,MUTED);
        if(active) fill(cardX[i],594,276,4,ACCENT);
    }
    fill(54,632,1172,42,PANEL); drawText(message_,74,647,2,ACCENT);
    drawText("D PAD MOVE   X SELECT   O BACK",720,647,1,MUTED);
    SDL_RenderPresent(renderer_);
}
void Renderer::shutdown() {
    if(renderer_) { SDL_DestroyRenderer(renderer_); renderer_=nullptr; }
    if(window_) { SDL_DestroyWindow(window_); window_=nullptr; }
}
} // namespace apex
